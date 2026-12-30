import os from 'node:os';

function isTailscaleIpv4(address) {
  const parts = address.split('.').map(Number);
  return (
    parts.length === 4 &&
    parts.every((part) => Number.isInteger(part) && part >= 0 && part <= 255) &&
    parts[0] === 100 &&
    parts[1] >= 64 &&
    parts[1] <= 127
  );
}

export function getTailscaleAddress({ configuredAddress, interfaces = os.networkInterfaces() } = {}) {
  if (configuredAddress && isTailscaleIpv4(configuredAddress)) return configuredAddress;

  for (const addresses of Object.values(interfaces)) {
    for (const entry of addresses || []) {
      if (entry.family === 'IPv4' && !entry.internal && isTailscaleIpv4(entry.address)) {
        return entry.address;
      }
    }
  }

  return undefined;
}
