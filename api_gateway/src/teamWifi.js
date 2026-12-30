import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const run = promisify(execFile);
// Recheck the active Windows route on each authorized request, even after a network change.
export async function onTeamWifi(address = '192.168.0.151') {
  if (!['192.168.0.151', '192.168.0.188', '192.168.0.161', '192.168.0.162'].includes(address)) return false;
  if (process.platform !== 'win32') return false;
  const command = [
    "$ErrorActionPreference = 'Stop'",
    `$route = Find-NetRoute -RemoteIPAddress ${address} | Where-Object IPAddress -eq '192.168.0.152'`,
    "if (!$route -or $route.InterfaceAlias -ne 'WiFi') { exit 1 }",
    "if ((Get-NetConnectionProfile -InterfaceIndex $route.InterfaceIndex).Name -ne 'Garfield 2') { exit 1 }",
    "Write-Output 'OK'",
  ].join('; ');
  try {
    const { stdout } = await run(process.env.SystemRoot + '\\System32\\WindowsPowerShell\\v1.0\\powershell.exe',
      ['-NoProfile', '-NonInteractive', '-Command', command], { windowsHide: true, timeout: 5000 });
    return stdout.trim() === 'OK';
  } catch {
    return false;
  }
}
