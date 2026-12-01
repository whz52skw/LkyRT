# 一键创建仓库并推送（需要 GitHub 用户名 + Personal Access Token）
#
# 用法：
#   .\push.ps1 -User "你的GitHub用户名" -Token "ghp_xxxxxxxx"
#   .\push.ps1 -User "xxx" -Token "ghp_xxx" -RepoName "LkyRT" -Private
#
# Token 权限要求：
#   classic token  → 勾 repo（要建仓库就得有 repo 全权）
#   fine-grained   → Administration: Read and write + Contents: Read and write（All repositories）
#   推完记得去 GitHub 设置里把 token 删掉。

param(
    [Parameter(Mandatory = $true)][string]$User,
    [Parameter(Mandatory = $true)][string]$Token,
    [string]$RepoName = "LkyRT",
    [string]$Description = "vivo X300 (PD2509 / kernel 6.12.58) 一键临时 root · CVE-2026-98260",
    [switch]$Private
)

$ErrorActionPreference = 'Stop'
$repoDir = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $repoDir '.git'))) { throw "找不到 git 仓库：$repoDir" }

$api = "https://api.github.com/repos/$User/$RepoName"
$headers = @{
    Authorization          = "token $Token"
    Accept                 = "application/vnd.github+json"
    "User-Agent"           = "LkyRT-push"
    "X-GitHub-Api-Version" = "2022-11-28"
}

# 1) 仓库不存在就建
try {
    $null = Invoke-RestMethod -Uri $api -Headers $headers -Method Get -TimeoutSec 30
    Write-Host "[1/3] 仓库已存在：$User/$RepoName" -ForegroundColor Yellow
} catch {
    Write-Host "[1/3] 创建仓库：$User/$RepoName" -ForegroundColor Cyan
    $body = @{
        name        = $RepoName
        description = $Description
        private     = [bool]$Private
        auto_init   = $false
        has_issues  = $true
        has_wiki    = $false
    } | ConvertTo-Json
    $null = Invoke-RestMethod -Uri "https://api.github.com/user/repos" -Headers $headers -Method Post `
        -Body $body -ContentType "application/json" -TimeoutSec 60
}

# 2) 设置远端（token 只写进本地 git 配置，不进仓库）
Push-Location $repoDir
try {
    $remote = "https://$User`:$Token@github.com/$User/$RepoName.git"
    $exists = (& git remote) 2>$null
    if ($exists -contains 'origin') {
        & git remote set-url origin $remote
    } else {
        & git remote add origin $remote
    }
    Write-Host "[2/3] 远端已设置" -ForegroundColor Cyan

    # 3) 推送
    & git push -u origin main
    Write-Host "[3/3] 推送完成" -ForegroundColor Green
    Write-Host ""
    Write-Host "仓库地址： https://github.com/$User/$RepoName" -ForegroundColor Green
    Write-Host ""
    Write-Host "别忘了：1) 去 GitHub 设置里删除这个 token  2) 在网页上发一个 Release，把 release/LkyRT-1.0.0-debug.apk 传上去" -ForegroundColor Yellow
} finally {
    Pop-Location
}