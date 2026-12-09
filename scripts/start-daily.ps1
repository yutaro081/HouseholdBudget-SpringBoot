# 家計簿の毎日用の起動（issue 044。設計書 1.6）。
# スタートメニューのアイコン「家計簿」から動く（install-daily.ps1 が、%LOCALAPPDATA%\HouseholdBudget\ に写して、アイコンを作る）。
# 1. 8080 番がもう使われていたら、起動せずにブラウザだけ開く（使っているのが開発用なら、そう知らせる）。
# 2. 使われていなければ、jar を最小化した窓で起動する（窓を閉じれば止まる）。自分のパソコンからだけ開けるよう、127.0.0.1 で待ち受ける。
# 3. 1 秒ごとにログインの画面を確かめ、つながったらブラウザを開く。Java が止まったとき・時間内につながらないときは知らせる。
# DB の接続は、アプリが環境変数（ユーザーの範囲）から読む。このスクリプトは、その値を読まない・出さない。
# このファイルは BOM 付きの UTF-8（Windows PowerShell 5.1 が日本語を読めるように）。

$AppDir = $PSScriptRoot
$Jar = Join-Path $AppDir 'household-budget.jar'
$LogFile = Join-Path $AppDir 'logs\household-budget.log'
$OpenUrl = 'http://localhost:8080/'
$CheckUrl = 'http://127.0.0.1:8080/login'
$TimeoutSeconds = 90

Add-Type -AssemblyName PresentationFramework

function Show-Notice([string]$Text, [string]$Icon) {
    [System.Windows.MessageBox]::Show($Text, '家計簿', 'OK', $Icon) | Out-Null
}

# 1. 8080 番が使われているか
$listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($listener) {
    $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)" -ErrorAction SilentlyContinue
    if (-not ($owner -and $owner.CommandLine -and $owner.CommandLine.Contains($Jar))) {
        Show-Notice '開発用（VS Code など）のアプリが動いています。毎日用は起動せず、動いているほうをブラウザで開きます。' 'Information'
    }
    Start-Process $OpenUrl
    exit 0
}

# 2. jar を起動する（Java は JAVA_HOME から探す）
$Java = $null
if ($env:JAVA_HOME) {
    $Java = Join-Path $env:JAVA_HOME 'bin\java.exe'
}
if (-not $Java -or -not (Test-Path $Java)) {
    Show-Notice 'Java が見つかりません。環境変数 JAVA_HOME を確かめてください。' 'Error'
    exit 1
}
if (-not (Test-Path $Jar)) {
    Show-Notice "毎日用の jar がありません。リポジトリの scripts\install-daily.ps1 を実行してください。`n（探した場所：$Jar）" 'Error'
    exit 1
}

$arguments = @('-jar', "`"$Jar`"", '--server.address=127.0.0.1', "--logging.file.name=`"$LogFile`"")
$process = Start-Process -FilePath $Java -ArgumentList $arguments -WorkingDirectory $AppDir -WindowStyle Minimized -PassThru

# 3. つながるまで待つ
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    if ($process.HasExited) {
        Show-Notice "家計簿を起動できませんでした。MySQL が動いているか確かめてください。`nログ：$LogFile" 'Error'
        exit 1
    }
    try {
        $response = Invoke-WebRequest -Uri $CheckUrl -UseBasicParsing -TimeoutSec 2
        if ($response.StatusCode -eq 200) {
            Start-Process $OpenUrl
            exit 0
        }
    } catch {
        # まだ起動中（つながらない）。少し待って、もう一度確かめる
    }
    Start-Sleep -Seconds 1
}
Show-Notice "$TimeoutSeconds 秒待っても、家計簿が起動しませんでした。タスクバーの黒い窓と、ログを確かめてください。`nログ：$LogFile" 'Warning'
exit 1
