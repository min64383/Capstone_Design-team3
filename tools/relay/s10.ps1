<#
.SYNOPSIS
데모 중계 S10 도우미(M67 설계 3.6절). bench 빌드가 설치된 S10이 adb로 연결돼 있어야 한다.

.DESCRIPTION
  -Url http://<PC IP>:8080  기기 파일 relay.override.json을 넣는다(업로더 켜기). 업로드 열쇠는 data/relay/server.json에서 읽는다.
  -Off                      기기 파일을 뺀다(업로더 끄기).
  -Clips                    bench 앱의 말 소리 만들기 화면을 띄우고, 끝나면 data/relay/clips로 가져온다.
  -Install                  S10과 중계 서버를 같은 코드로 맞춘다: 지금 작업 트리로 bench 빌드를 S10에 깔고(:app:installBench),
                            그 앱으로 말 소리 모음을 다시 만들고(-Clips), 돌고 있는 중계 서버를 끄고 같은 트리로 새 창에 다시 띄운다.
                            서버는 S10이 보낸 설정 층과 자기 코드로 소리를 만들므로, S10을 바꿀 때마다 이것으로 함께 바꾼다.
  -Tune                     데모용 S10 설정 묶음(M74)을 adb로 적용한다: 4x MSAA 강제 끔, 애니메이션 배율 0, 절전 모드 끔,
                            블루투스·위치 끔, 백그라운드 앱 정리. 밝기는 바꾸지 않는다(깊이 멈춤 때 동행자가 실외에서 화면을 보고
                            앱을 다시 켜야 함, 밝기의 열 효과는 재지 못함). 바꾸기 전 값은 git 밖
                            data/relay/s10_settings_before.json에 남긴다(이미 있으면 덮어쓰지 않는다). 앱을 켜기 전에 한다(4x MSAA는 앱 시작 때 읽힘).
  -Untune                   그 파일의 값으로 되돌리고 파일을 지운다.
  -Show                     지금 값과 화면 해상도를 보여 준다(해상도는 adb로 바꾸지 않는다).
기기 파일은 작동 화면이 다시 열릴 때 읽는다. 열쇠는 화면에 찍지 않는다.

.EXAMPLE
powershell -File tools\relay\s10.ps1 -Url http://192.168.0.5:8080
powershell -File tools\relay\s10.ps1 -Install
powershell -File tools\relay\s10.ps1 -Tune
#>
param([string]$Url, [switch]$Off, [switch]$Clips, [switch]$Install, [switch]$Tune, [switch]$Untune, [switch]$Show)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$pkg = 'hearspace.app'
$remote = "/sdcard/Android/data/$pkg/files"

# 설정 묶음 B(M74): 이름, 읽기 명령, 쓰기 명령({0} = 값), 데모 값. 'null'(설정 없음)으로 되돌릴 때는 Del 명령을 쓴다.
$tuneItems = @(
    @{ Name = 'window_animation_scale'; Get = 'settings get global window_animation_scale'; Set = 'settings put global window_animation_scale {0}'; Del = 'settings delete global window_animation_scale'; Tune = '0' },
    @{ Name = 'transition_animation_scale'; Get = 'settings get global transition_animation_scale'; Set = 'settings put global transition_animation_scale {0}'; Del = 'settings delete global transition_animation_scale'; Tune = '0' },
    @{ Name = 'animator_duration_scale'; Get = 'settings get global animator_duration_scale'; Set = 'settings put global animator_duration_scale {0}'; Del = 'settings delete global animator_duration_scale'; Tune = '0' },
    @{ Name = 'low_power'; Get = 'settings get global low_power'; Set = 'settings put global low_power {0}'; Del = 'settings delete global low_power'; Tune = '0' },
    # S10(Android 12)에서 확인(M74): adb shell이 debug.* 속성을 쓸 수 있음, 블루투스는 svc bluetooth(cmd bluetooth_manager는 없음), cmd location 됨
    @{ Name = 'debug.egl.force_msaa'; Get = 'getprop debug.egl.force_msaa'; Set = "setprop debug.egl.force_msaa '{0}'"; Del = "setprop debug.egl.force_msaa ''"; Tune = 'false' },
    @{ Name = 'bluetooth'; Get = 'settings get global bluetooth_on'; Set = 'svc bluetooth {0}'; Map = @{ '0' = 'disable'; '1' = 'enable' }; Tune = '0' },
    @{ Name = 'location'; Get = 'cmd location is-location-enabled'; Set = 'cmd location set-location-enabled {0}'; Tune = 'false' }
)
$tuneFile = Join-Path $root 'data\relay\s10_settings_before.json'

function Read-S10Settings {
    $v = [ordered]@{}
    foreach ($it in $tuneItems) { $v[$it.Name] = ((adb shell $it.Get) -join ' ').Trim() }
    $v
}

function Write-S10Setting($it, [string]$value) {
    if ($value -eq '' -or $value -eq 'null') {
        if ($it.Del) { adb shell $it.Del | Out-Null }
        return
    }
    $arg = if ($it.Map) { $it.Map[$value] } else { $value }
    adb shell ($it.Set -f $arg) | Out-Null
}

if ($Show) {
    (Read-S10Settings).GetEnumerator() | ForEach-Object { '{0,-28} {1}' -f $_.Key, $_.Value }
    adb shell wm size
    adb shell wm density
}

if ($Tune) {
    $before = Read-S10Settings
    if (Test-Path $tuneFile) { Write-Host "keeping saved values in $tuneFile (run -Untune to restore them)" }
    else {
        New-Item -ItemType Directory -Force (Split-Path $tuneFile) | Out-Null
        [IO.File]::WriteAllText($tuneFile, ($before | ConvertTo-Json), (New-Object Text.UTF8Encoding $false))
    }
    foreach ($it in $tuneItems) { Write-S10Setting $it $it.Tune }
    adb shell am kill-all | Out-Null
    $after = Read-S10Settings
    foreach ($it in $tuneItems) { '{0,-28} {1} -> {2}' -f $it.Name, $before[$it.Name], $after[$it.Name] }
    adb shell wm size
    Write-Host 'tuned. Check resolution above (FHD+ 2280x1080 expected) and start the app now'
}

if ($Untune) {
    if (-not (Test-Path $tuneFile)) { throw "no saved values: $tuneFile" }
    $saved = [IO.File]::ReadAllText($tuneFile) | ConvertFrom-Json
    foreach ($it in $tuneItems) { Write-S10Setting $it ([string]$saved.($it.Name)) }
    $now = Read-S10Settings
    $diff = @($tuneItems | Where-Object { [string]$saved.($_.Name) -ne $now[$_.Name] })
    foreach ($it in $tuneItems) { '{0,-28} {1}' -f $it.Name, $now[$it.Name] }
    if ($diff.Count) { throw ('not restored: ' + (($diff | ForEach-Object { $_.Name }) -join ', ')) }
    Remove-Item $tuneFile
    Write-Host 'restored'
}

if ($Install) {
    # 1) 앱: 지금 작업 트리(서버와 같은 코드)로 bench 빌드
    & (Join-Path $root 'gradlew.bat') -p $root :app:installBench -q
    if ($LASTEXITCODE -ne 0) { throw 'installBench failed' }
    $Clips = $true # 2) 말 소리 모음도 새 앱으로(문장 목록이 바뀌었을 수 있음)
}

if ($Url) {
    $server = [IO.File]::ReadAllText((Join-Path $root 'data\relay\server.json')) | ConvertFrom-Json
    if (-not $server.uploadKey) { throw 'data\relay\server.json has no uploadKey' }
    $tmp = [IO.Path]::GetTempFileName()
    $json = @{ serverUrl = $Url; uploadKey = $server.uploadKey } | ConvertTo-Json -Compress
    [IO.File]::WriteAllText($tmp, $json, (New-Object Text.UTF8Encoding $false))
    try { adb push $tmp "$remote/relay.override.json" | Out-Null } finally { Remove-Item $tmp }
    Write-Host "relay on: $Url (reopen the user-mode screen)"
}

if ($Off) {
    adb shell rm -f "$remote/relay.override.json"
    Write-Host 'relay off (reopen the user-mode screen)'
}

if ($Clips) {
    adb shell rm -rf "$remote/relay-clips"
    adb shell am start -n "$pkg/hearspace.app.relay.ClipMakerActivity" | Out-Null
    $deadline = (Get-Date).AddMinutes(5)
    do {
        Start-Sleep -Seconds 2
        $ls = @(adb shell ls "$remote/relay-clips/" 2>$null)
    } until (($ls -match 'done.txt|failed.txt') -or ((Get-Date) -gt $deadline))
    if ($ls -match 'failed.txt') { adb shell cat "$remote/relay-clips/failed.txt"; throw 'clip maker failed' }
    if (-not ($ls -match 'done.txt')) { throw 'clip maker timed out (5 min)' }
    $out = Join-Path $root 'data\relay\clips'
    New-Item -ItemType Directory -Force $out | Out-Null
    adb pull "$remote/relay-clips/." $out | Out-Null
    Remove-Item (Join-Path $out 'done.txt') -ErrorAction SilentlyContinue
    $n = @(Get-ChildItem $out -Filter *.wav).Count
    Write-Host "clips: $n wav in data\relay\clips (restart the relay server to load them)"
    Get-Content -Encoding UTF8 (Join-Path $out 'voice.txt')
}

if ($Install) {
    # 3) 서버: 돌고 있으면 끄고 같은 트리로 새 창에 띄운다(말 소리 모음은 서버가 시작할 때 읽는다)
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
        Where-Object { $_.CommandLine -match 'hearspace\.viewer\.RelayServerKt' } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force; Write-Host "relay server stopped (pid $($_.ProcessId))" }
    Start-Process powershell -WorkingDirectory $root -ArgumentList '-NoExit', '-Command', '.\gradlew.bat :viewer:relay'
    $hash = (git -C $root describe --always --dirty --exclude=*).Trim()
    Write-Host "S10 and relay server: same tree ($hash). Relay server starting in a new window"
}

if (-not ($Url -or $Off -or $Clips -or $Install -or $Tune -or $Untune -or $Show)) { Get-Help $PSCommandPath -Detailed }
