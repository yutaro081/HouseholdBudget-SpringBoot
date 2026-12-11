# 家計簿の毎日用の jar を作って入れ替える（issue 044。設計書 1.6）。本人が、リポジトリのフォルダで実行する。
#   powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\install-daily.ps1
# 1. main で、コミットしていない変更がないことを確かめる。
# 2. 8080 番が使われていたら止まる（clean が target を消すので、動いている開発用のアプリが止まる・おかしくなる。毎日用の jar も上書きできない）。
# 3. 今の main がタグそのものなら、テストを飛ばして jar を作る（タグを付けるときに、全体のテストを通しているため）。
#    タグそのものでなければ、テストを流してから jar を作る。どちらにしたかを画面に出す。
# 4. できた jar の中に DevTools があれば、入れ替えずに止まる。
# 5. jar・起動のスクリプト・版（version.txt）を %LOCALAPPDATA%\HouseholdBudget\ に写し、スタートメニューにアイコン「家計簿」を作る。
# リポジトリの記録は変えない（コミット・タグ・ブランチの切り替えをしない）。DB の接続の値は、読まない・出さない。
# このファイルは BOM 付きの UTF-8（Windows PowerShell 5.1 が日本語を読めるように）。

$Repo = Split-Path $PSScriptRoot -Parent
$AppDir = Join-Path $env:LOCALAPPDATA 'HouseholdBudget'

function Stop-WithMessage([string]$Text) {
    Write-Host $Text -ForegroundColor Red
    Write-Host '毎日用は入れ替えていません。' -ForegroundColor Red
    exit 1
}

Set-Location $Repo

# 1. main で、変更がないこと
$branch = (git rev-parse --abbrev-ref HEAD).Trim()
if ($branch -ne 'main') {
    Stop-WithMessage "今のブランチは main ではありません（$branch）。main に切り替えてから実行してください。"
}
if (git status --porcelain) {
    Stop-WithMessage 'コミットしていない変更があります。main を、変更のない状態にしてから実行してください。'
}

# 2. 8080 番が使われていないこと
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    Stop-WithMessage '8080 番が使われています（開発用か毎日用のアプリが動いています）。止めてから、もう一度実行してください。'
}

# 3. jar を作る（タグそのものなら、テストを飛ばす）
$tag = cmd /c 'git describe --tags --exact-match 2>nul'
if ($LASTEXITCODE -eq 0 -and $tag) {
    $version = "$tag".Trim()
    Write-Host "今の main はタグ $version そのものです。タグを付けるときに全体のテストを通しているので、テストを飛ばして jar を作ります。" -ForegroundColor Cyan
    & .\mvnw.cmd clean package -DskipTests
} else {
    $version = (git describe --tags --always).Trim()
    Write-Host "今の main はタグそのものではありません（$version）。テストを流してから jar を作ります。" -ForegroundColor Cyan
    & .\mvnw.cmd clean package
}
if ($LASTEXITCODE -ne 0) {
    Stop-WithMessage 'jar を作れませんでした（テストの失敗など）。上の表示を確かめてください。'
}

$built = Get-ChildItem (Join-Path $Repo 'target') -Filter 'household-budget-*.jar' | Select-Object -First 1
if (-not $built) {
    Stop-WithMessage 'target の中に jar が見つかりません。'
}

# 4. jar の中に DevTools がないこと
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($built.FullName)
try {
    $devtools = $zip.Entries | Where-Object { $_.FullName -like '*spring-boot-devtools*' }
} finally {
    $zip.Dispose()
}
if ($devtools) {
    Stop-WithMessage 'jar の中に spring-boot-devtools が入っています。pom.xml を確かめてください。'
}

# 5. 写す（毎日用が動いていると、jar は上書きできない。2 で止めている）
New-Item -ItemType Directory -Force -Path $AppDir | Out-Null
Copy-Item -Path $built.FullName -Destination (Join-Path $AppDir 'household-budget.jar') -Force
Copy-Item -Path (Join-Path $PSScriptRoot 'start-daily.ps1') -Destination (Join-Path $AppDir 'start-daily.ps1') -Force
# スタートメニューのアイコンに使う（アプリのタブと同じアイコン。v1.30.2）
Copy-Item -Path (Join-Path $Repo 'src\main\resources\static\favicon.ico') -Destination (Join-Path $AppDir 'favicon.ico') -Force
Set-Content -Path (Join-Path $AppDir 'version.txt') -Value "$version（$(Get-Date -Format 'yyyy-MM-dd HH:mm') に入れ替え）" -Encoding UTF8

# スタートメニューのアイコン（実行ポリシーは変えず、このアイコンからだけ、起動のスクリプトを動かす）
$startMenu = Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs'
$shell = New-Object -ComObject WScript.Shell
$shortcut = $shell.CreateShortcut((Join-Path $startMenu '家計簿.lnk'))
$shortcut.TargetPath = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
$shortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$(Join-Path $AppDir 'start-daily.ps1')`""
$shortcut.WorkingDirectory = $AppDir
$shortcut.Description = '家計簿（毎日用）を起動して、ブラウザで開く'
$shortcut.IconLocation = "$(Join-Path $AppDir 'favicon.ico'),0"
$shortcut.Save()

Write-Host "毎日用を $version に入れ替えました（$AppDir）。スタートメニューの「家計簿」から起動できます。" -ForegroundColor Green
