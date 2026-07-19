# Adds the TestSprite MCP server to Claude Desktop config (claude_desktop_config.json).
# Reads the API key from testsprite_tests/tmp/config.json so no secret lives in this script.
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$srcCfgPath  = Join-Path $projectRoot 'testsprite_tests\tmp\config.json'
$srcCfg      = Get-Content $srcCfgPath -Raw | ConvertFrom-Json
$apiKey      = $srcCfg.executionArgs.envs.API_KEY
if (-not $apiKey) { throw "API_KEY not found in $srcCfgPath" }

$cfgPath = Join-Path $env:APPDATA 'Claude\claude_desktop_config.json'
$cfg = if (Test-Path $cfgPath) { Get-Content $cfgPath -Raw | ConvertFrom-Json } else { [pscustomobject]@{} }
if ($null -eq $cfg) { $cfg = [pscustomobject]@{} }

if (-not $cfg.PSObject.Properties['mcpServers']) {
    $cfg | Add-Member -MemberType NoteProperty -Name mcpServers -Value ([pscustomobject]@{})
}

$ts = [pscustomobject]@{
    command = 'npx'
    args    = @('-y', '@testsprite/testsprite-mcp@latest')
    env     = [pscustomobject]@{ API_KEY = $apiKey }
}

if ($cfg.mcpServers.PSObject.Properties['testsprite']) {
    $cfg.mcpServers.testsprite = $ts
} else {
    $cfg.mcpServers | Add-Member -MemberType NoteProperty -Name testsprite -Value $ts
}

if (Test-Path $cfgPath) { Copy-Item $cfgPath "$cfgPath.bak" -Force }
$cfg | ConvertTo-Json -Depth 10 | Set-Content $cfgPath -Encoding UTF8

$names = ($cfg.mcpServers.PSObject.Properties.Name) -join ', '
"OK $(Get-Date -Format s) mcpServers: $names" | Set-Content (Join-Path $PSScriptRoot 'mcp-config-result.txt') -Encoding UTF8
Write-Host "Done. mcpServers: $names"
