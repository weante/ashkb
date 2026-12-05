# verify-doc-hygiene.ps1 — executable replacement for prose rules that agents kept
# restating in handoff/spec markdown. Pure PowerShell (no JDK/Gradle needed).
# Exit 0 = clean; exit 1 = violations (listed).  Run: pwsh -File tools/verify-doc-hygiene.ps1
param([string]$Repo = (Split-Path $PSScriptRoot -Parent))
$ErrorActionPreference = 'Stop'
# -Repo 可能是相对路径（CI 里是 `-Repo .`）。下面所有相对路径都用 Substring 算，
# 必须先解析成绝对路径，否则 `-Repo .` 会把盘符切掉，allowlist 永远匹配不上。
$Repo = (Resolve-Path -LiteralPath $Repo).Path

# archive/ 存的是被裁掉的原文与审计报告，不属于「工作树里的现行指示」，一律跳过。
$skipDirs = @('_ablation','_pruned','archive','build-env','node_modules','.venv','.git','build')
$allowlist = @(
  'patient-health-app\README.md',
  'patient-health-app\README.en.md',
  'patient-health-app\CHANGELOG.md',
  'patient-health-app\HANDOFF.md',
  'patient-health-app\HANDOFF-STATUS.md'
)
$md = Get-ChildItem -Path $Repo -Recurse -File -Filter *.md |
  Where-Object { $rel = $_.FullName.Substring($Repo.Length+1); -not ($skipDirs | Where-Object { $rel -like "$_\*" }) }
$index = Get-ChildItem -Path $Repo -Recurse -File -Include *.kt,*.kts,*.xml,*.json |
  Where-Object { $rel = $_.FullName.Substring($Repo.Length+1); -not ($skipDirs | Where-Object { $rel -like "$_\*" }) }
$violations = New-Object System.Collections.Generic.List[string]

foreach($f in $md){
  $rel = $f.FullName.Substring($Repo.Length+1)
  $text = Get-Content $f.FullName -Raw -Encoding UTF8
  if($null -eq $text){ continue }
  $lines = $text -split "`n"

  # C1 SINGLE-SOURCE-OF-TRUTH: outside the allowlist, a doc must not assert a *current*
  # version/versionCode. Version lives only in app/build.gradle.kts (and the 5 allowed docs).
  # allowlist 写的是 `patient-health-app\...`，但 CI checkout 的根目录本身就是
  # patient-health-app，两种根目录布局都要能匹配，所以按后缀判断。
  if(-not ($allowlist | Where-Object { $_ -eq $rel -or $_.EndsWith($rel) })){
    for($i=0;$i -lt $lines.Count;$i++){
      if($lines[$i] -match 'versionCode\s*(=|：|:)\s*\d{2,3}' -or $lines[$i] -match '当前\s*`?v\d+\.\d+\.\d+'){
        $violations.Add("SINGLE_SOURCE  ${rel}:$($i+1)  asserts a current version -> move to app/build.gradle.kts")
      }
    }
  }

  # C2 POINTER-RESOLUTION: every file:line citation must resolve to an existing non-blank line.
  # CHANGELOG.md is an append-only historical log; its old entries legitimately cite
  # files that have since been deleted, so it is exempt from pointer resolution.
  if($rel -notlike '*CHANGELOG.md'){
  foreach($m in [regex]::Matches($text,'([A-Za-z0-9_][\w./\\-]*\.(?:kts|kt|xml|json)):(\d+)(?:-(\d+))?')){
    $path = $m.Groups[1].Value; $ln = [int]$m.Groups[2].Value
    $cand = @((Join-Path $Repo $path), (Join-Path $Repo ('patient-health-app\'+$path)))
    $cand += (Join-Path $Repo ('patient-health-app\app\src\main\java\com\ashkb\app\'+$path))
    $cand += (Join-Path $Repo ('patient-health-app\app\src\test\java\com\ashkb\app\'+$path))
    $hit = $cand | Where-Object { Test-Path $_ } | Select-Object -First 1
    if(-not $hit){ $hit = ($index | Where-Object { $_.Name -eq (Split-Path $path -Leaf) } | Select-Object -First 1).FullName }
    $cand2 = $hit
    if(-not $cand2){ $violations.Add("POINTER       ${rel}  -> $path`:${ln} file not found"); continue }
    $fl = (Get-Content $cand2 -Encoding UTF8)
    if($ln -gt $fl.Count -or [string]::IsNullOrWhiteSpace($fl[$ln-1])){
      $violations.Add("POINTER       ${rel}  -> $path`:${ln} line empty/out-of-range (file has $($fl.Count) lines)")
    }
  }
  }

  # C4 NO-STALE-DB-IN-HEADER: the first 10 lines must not claim a DB version other than 22.
  for($i=0;$i -lt [Math]::Min(10,$lines.Count);$i++){
    if($lines[$i] -match 'ASHKB_DB_VERSION`?\s*(?:=|为|仍)?\s*\*{0,2}(\d{1,3})\b'){
      $v = $matches[1]
      if($v -ne '22'){ $violations.Add("STALE_DB      ${rel}:$($i+1)  header asserts DB v$v (code = 22)") }
    }
  }
}

# C3 AGENTS BUDGET: root AGENTS.md must stay <=20 lines, carry no version/test-count facts.
$agents = Join-Path $Repo 'AGENTS.md'
if(Test-Path $agents){
  $al = Get-Content $agents -Encoding UTF8
  if($al.Count -gt 20){ $violations.Add("AGENTS_BUDGET AGENTS.md has $($al.Count) lines (budget 20)") }
  $at = $al -join "`n"
  if($at -match 'versionCode\s*(=|：|:)\s*\d' ){ $violations.Add("AGENTS_BUDGET AGENTS.md hard-codes a versionCode") }
  if($at -match '\b\d{3,}\s*条'){ $violations.Add("AGENTS_BUDGET AGENTS.md hard-codes a test count") }
}

"scanned $($md.Count) markdown files under $Repo"
if($violations.Count -eq 0){ "PASS: 0 violations"; exit 0 }
$violations | Group-Object { ($_ -split '\s+')[0] } | ForEach-Object { "[$($_.Name)] $($_.Count)" }
$violations | Select-Object -First 60 | ForEach-Object { "  $_" }
"FAIL: $($violations.Count) violation(s)"
exit 1
