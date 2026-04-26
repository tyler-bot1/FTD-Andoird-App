<#
.SYNOPSIS
  End-to-end AI analysis tests: create session, post OBD readings, stream /analyze.

.PARAMETER Token
  Bearer JWT. If omitted, uses $env:FTD_API_TOKEN or tries adb logcat extraction.

.PARAMETER JsonPath
  Path to ai_analysis_scenario_datasets.json
#>
param(
  [string]$Token = "",
  [string]$JsonPath = "$PSScriptRoot\ai_analysis_scenario_datasets.json"
)

$ErrorActionPreference = "Stop"

function Get-TokenFromAdb {
  $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
  if (-not (Test-Path $adb)) { return $null }
  $line = (& $adb logcat -d -s "okhttp.OkHttpClient" 2>$null | Select-String "Authorization: Bearer" | Select-Object -Last 1)
  if (-not $line) { return $null }
  if ($line.Line -match "Bearer (eyJ[^\s]+)") { return $Matches[1] }
  return $null
}

if (-not $Token) {
  if ($env:FTD_API_TOKEN) { $Token = $env:FTD_API_TOKEN }
  else { $Token = Get-TokenFromAdb }
}
if (-not $Token) {
  Write-Error "No JWT. Set `$env:FTD_API_TOKEN or pass -Token, or run emulator with app logged in."
}

$data = Get-Content $JsonPath -Raw | ConvertFrom-Json
$base = $data.apiBase.TrimEnd('/')

$headers = @{
  "Authorization" = "Bearer $Token"
  "Content-Type"  = "application/json"
}

# Verify auth
$me = Invoke-RestMethod -Uri "$base/auth/me" -Headers @{ Authorization = "Bearer $Token" }
Write-Host "Authenticated as: $($me.username) ($($me.role))" -ForegroundColor Green

$results = @()

foreach ($sc in $data.scenarios) {
  Write-Host "`n======== $($sc.id) $($sc.label) ========" -ForegroundColor Cyan

  $swTotal = [System.Diagnostics.Stopwatch]::StartNew()

  # Create session
  $body = $sc.session | ConvertTo-Json -Depth 6 -Compress
  $session = Invoke-RestMethod -Uri "$base/diagnostics/sessions" -Method Post -Headers $headers -Body $body
  $sessionId = $session.id
  Write-Host "  Session created: id=$sessionId $($session.vehicleMake) $($session.vehicleModel) $($session.vehicleYear)"

  # Post readings
  $readingCount = 0
  foreach ($r in $sc.readings) {
    $rb = $r | ConvertTo-Json -Depth 6 -Compress
    $null = Invoke-RestMethod -Uri "$base/diagnostics/sessions/$sessionId/readings" -Method Post -Headers $headers -Body $rb
    $readingCount++
  }
  Write-Host "  Readings posted: $readingCount"

  # Verify session has readings
  $sessCheck = Invoke-RestMethod -Uri "$base/diagnostics/sessions/$sessionId" -Headers @{ Authorization = "Bearer $Token" }
  $readingsOnServer = @($sessCheck.readings).Count
  if ($readingsOnServer -lt $readingCount) {
    Write-Warning "  Server reading count ($readingsOnServer) < posted ($readingCount)"
  } else {
    Write-Host "  Server confirms readings: $readingsOnServer"
  }

  # Stream analyze (matches app: POST + Accept text/event-stream + JSON body)
  $analyzeUrl = "$base/diagnostics/sessions/$sessionId/analyze"
  $streamBody = $sc.streamRequest | ConvertTo-Json -Depth 10 -Compress

  Add-Type -AssemblyName System.Net.Http
  $handler = New-Object System.Net.Http.HttpClientHandler
  $client = New-Object System.Net.Http.HttpClient($handler)
  $client.Timeout = [TimeSpan]::FromMinutes(6)
  $client.DefaultRequestHeaders.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue("Bearer", $Token)
  $client.DefaultRequestHeaders.Accept.ParseAdd("text/event-stream")

  $req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Post, $analyzeUrl)
  $req.Content = [System.Net.Http.StringContent]::new($streamBody, [System.Text.Encoding]::UTF8, "application/json")

  $swStream = [System.Diagnostics.Stopwatch]::StartNew()
  $resp = $client.SendAsync($req, [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead).GetAwaiter().GetResult()
  $httpAnalyze = [int]$resp.StatusCode
  if (-not $resp.IsSuccessStatusCode) {
    $err = $resp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    Write-Warning "  Analyze failed HTTP $httpAnalyze : $err"
    $results += [pscustomobject]@{
      ScenarioId = $sc.id
      Label = $sc.label
      SessionId = $sessionId
      ReadingsPosted = $readingCount
      ReadingsOnServer = $readingsOnServer
      AnalyzeHttp = $httpAnalyze
      ElapsedMs = $swTotal.ElapsedMilliseconds
      StreamMs = $swStream.ElapsedMilliseconds
      ThemeHitRate = $null
      ThemesHit = $null
      ResponseChars = 0
      DiagnosisOk = $false
      Notes = "Analyze HTTP error"
    }
    continue
  }

  $stream = $resp.Content.ReadAsStreamAsync().GetAwaiter().GetResult()
  $reader = New-Object System.IO.StreamReader($stream)
  $fullText = [System.Text.StringBuilder]::new()
  $sseLines = 0
  while ($null -ne ($line = $reader.ReadLine())) {
    if ($line.StartsWith("data:")) {
      $payload = $line.Substring(5).Trim()
      if ($payload -eq "[DONE]" -or $payload -eq "") { continue }
      $sseLines++
      try {
        $j = $payload | ConvertFrom-Json
        if ($j.token) { [void]$fullText.Append($j.token) }
      } catch {
        # ignore parse errors for non-json lines
      }
    }
  }
  $swStream.Stop()
  $swTotal.Stop()
  $text = $fullText.ToString()
  $chars = $text.Length

  # Theme heuristic: expected keywords from scenario
  $themes = @($sc.expectedThemes)
  $hits = 0
  $hitList = @()
  $lower = $text.ToLowerInvariant()
  foreach ($t in $themes) {
    if ($lower.Contains($t.ToLowerInvariant())) {
      $hits++
      $hitList += $t
    }
  }
  $hitRate = if ($themes.Count -gt 0) { [math]::Round(100.0 * $hits / $themes.Count, 1) } else { $null }

  # Rough "diagnosis plausibility": response long enough + some structure
  $diagnosisOk = ($chars -gt 400) -and ($hitRate -ge 40)

  Write-Host "  Analyze HTTP: $httpAnalyze | Stream time: $($swStream.Elapsed.TotalSeconds.ToString('0.0'))s | Total: $($swTotal.Elapsed.TotalSeconds.ToString('0.0'))s"
  Write-Host "  Response chars: $chars | SSE data lines: $sseLines | Theme hit: $hits/$($themes.Count) ($hitRate%)"

  $snippet = if ($text.Length -gt 320) { $text.Substring(0, 320) + "..." } else { $text }
  Write-Host "  Snippet: $($snippet -replace '[\r\n]+',' ')"

  $results += [pscustomobject]@{
    ScenarioId = $sc.id
    Label = $sc.label
    SessionId = $sessionId
    ReadingsPosted = $readingCount
    ReadingsOnServer = $readingsOnServer
    AnalyzeHttp = $httpAnalyze
    ElapsedMs = [int]$swTotal.ElapsedMilliseconds
    StreamMs = [int]$swStream.ElapsedMilliseconds
    SseDataLines = $sseLines
    ResponseChars = $chars
    ThemeHitRatePct = $hitRate
    ThemesExpected = ($themes -join ",")
    ThemesHit = ($hitList -join ",")
    DiagnosisPlausible = $diagnosisOk
    Notes = ""
  }

  $client.Dispose()
}

Write-Host "`n======== SUMMARY ========" -ForegroundColor Yellow
$results | Format-Table -AutoSize

$csvPath = Join-Path $PSScriptRoot "ai_analysis_scenario_results.csv"
$results | Export-Csv -Path $csvPath -NoTypeInformation -Encoding UTF8
Write-Host "Results CSV: $csvPath" -ForegroundColor Green
