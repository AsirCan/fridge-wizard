// TestSprite MCP sunucusunu Claude Desktop yapılandırmasına ekler.
// API anahtarını testsprite_tests/tmp/config.json'dan okur; bu dosyada gizli bilgi yoktur.
const fs = require('fs');
const path = require('path');

const proj = 'C:\\Users\\canca\\AndroidStudioProjects\\BuzdolabiSihirbazi';
const src = JSON.parse(fs.readFileSync(path.join(proj, 'testsprite_tests', 'tmp', 'config.json'), 'utf8'));
const apiKey = src.executionArgs && src.executionArgs.envs && src.executionArgs.envs.API_KEY;
if (!apiKey) throw new Error('API_KEY bulunamadi: testsprite_tests/tmp/config.json');

const cfgPath = path.join(process.env.APPDATA, 'Claude', 'claude_desktop_config.json');
let cfg = {};
if (fs.existsSync(cfgPath)) {
  fs.copyFileSync(cfgPath, cfgPath + '.bak');
  const raw = fs.readFileSync(cfgPath, 'utf8').replace(/^﻿/, '');
  cfg = raw.trim() ? JSON.parse(raw) : {};
}
cfg.mcpServers = cfg.mcpServers || {};
cfg.mcpServers.testsprite = {
  command: 'npx',
  args: ['-y', '@testsprite/testsprite-mcp@latest'],
  env: { API_KEY: apiKey }
};
fs.writeFileSync(cfgPath, JSON.stringify(cfg, null, 2));
fs.writeFileSync(
  path.join(proj, 'qa', 'mcp-config-result.txt'),
  'OK ' + new Date().toISOString() + ' mcpServers: ' + Object.keys(cfg.mcpServers).join(', ')
);
console.log('Tamam: testsprite eklendi ->', cfgPath);
