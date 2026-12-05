# prune-docs.ps1 — 把「已判定为死文字」的 markdown 移出工作树，但先存档。
#
# 安全设计（2026-12-04 修正）：旧版先 Move 到 staging，一旦中途被沙箱拒绝再重试就会
# 在删除 staging 时把已移走的文件永久删除。现在改为：
#   1) Copy（不是 Move）到 staging；
#   2) 打包 zip；
#   3) 校验：zip 里的 .md 条目数 == staging 里的文件数，且逐条可查；不通过就中止；
#   4) 只有校验通过才删除原件。
#
# 用法：pwsh -File prune-docs.ps1 -Repo E:\ASHKB
param([string]$Repo = 'E:\ASHKB')

$ErrorActionPreference = 'Stop'
$staging    = Join-Path $Repo '_prune_staging'
$archiveDir = Join-Path $Repo 'archive'
$zip        = Join-Path $archiveDir ('docs-pruned-' + (Get-Date -Format 'yyyy-MM-dd') + '.zip')

$keep = @(
  'patient-health-app\README.md',
  'patient-health-app\README.en.md',
  'patient-health-app\CHANGELOG.md',
  'AGENTS.md',
  'KNOWN-GAPS.md',
  'patient-health-app\HANDOFF-STATUS.md'
)
$skip = @('_ablation','_prune_staging','archive','build-env','node_modules','.venv','.git','build')

New-Item -ItemType Directory -Force -Path $archiveDir | Out-Null
if (Test-Path $staging) { Remove-Item $staging -Recurse -Force }
New-Item -ItemType Directory -Force -Path $staging | Out-Null

$all  = Get-ChildItem $Repo -Recurse -File -Filter *.md | Where-Object {
  $rel = $_.FullName.Substring($Repo.Length + 1)
  -not ($skip | Where-Object { $rel -like "$_\*" })
}
$move = $all | Where-Object { $keep -notcontains $_.FullName.Substring($Repo.Length + 1) }
"total md=$($all.Count) keep=$($all.Count - $move.Count) prune=$($move.Count)"

# 1) COPY to staging (originals untouched at this point)
foreach ($f in $move) {
  $rel  = $f.FullName.Substring($Repo.Length + 1)
  $dest = Join-Path $staging $rel
  New-Item -ItemType Directory -Force -Path (Split-Path $dest) | Out-Null
  Copy-Item $f.FullName $dest -Force
}

# 2) zip
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path (Join-Path $staging '*') -DestinationPath $zip -CompressionLevel Optimal

# 3) VERIFY before deleting anything
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead($zip)
$entries = $z.Entries | Where-Object { $_.FullName -like '*.md' } | ForEach-Object { $_.FullName }
$z.Dispose()
$staged = Get-ChildItem $staging -Recurse -File
"zip md entries=$($entries.Count) staged files=$($staged.Count)"
if ($entries.Count -ne $staged.Count) { throw "ABORT: zip/staging count mismatch — nothing deleted" }
$set = [System.Collections.Generic.HashSet[string]]::new([string[]]$entries)
foreach ($s in $staged) {
  $rel = $s.FullName.Substring($staging.Length + 1)
  if (-not $set.Contains($rel)) { throw "ABORT: $rel missing from zip — nothing deleted" }
}
"verified: every staged file is in the zip"

# 4) only now delete
foreach ($f in $move) { Remove-Item $f.FullName -Force }
Remove-Item $staging -Recurse -Force
"done: originals removed. remaining md:"
Get-ChildItem $Repo -Recurse -File -Filter *.md | Where-Object {
  $rel = $_.FullName.Substring($Repo.Length + 1); -not ($skip | Where-Object { $rel -like "$_\*" })
} | ForEach-Object { "  $($_.FullName.Substring($Repo.Length + 1))  $($_.Length)" }
