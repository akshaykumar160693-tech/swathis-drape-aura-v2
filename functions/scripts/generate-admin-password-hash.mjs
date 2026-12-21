import { randomBytes, scryptSync } from 'node:crypto';
import process from 'node:process';

if (!process.stdin.isTTY || typeof process.stdin.setRawMode !== 'function') {
  process.stderr.write('Run this command in an interactive terminal so the password can be entered without echo.\n');
  process.exit(1);
}

process.stdout.write('Enter the new Admin password (input hidden): ');
process.stdin.setRawMode(true);
process.stdin.resume();

let password = '';
let finished = false;

function finish() {
  if (finished) return;
  finished = true;
  process.stdin.setRawMode(false);
  process.stdin.pause();

  if (password.length < 8) {
    process.stderr.write('\nUse a password with at least 8 characters.\n');
    process.exit(1);
  }

  const salt = randomBytes(16).toString('hex');
  const hash = scryptSync(password, salt, 64).toString('hex');
  password = '';
  process.stdout.write('\nCopy this value into Firebase Secret Manager as ADMIN_PASSWORD_HASH:\n');
  process.stdout.write(salt + ':' + hash + '\n');
}

process.stdin.on('data', chunk => {
  for (const char of chunk.toString('utf8')) {
    if (char === '\u0003') {
      process.stdin.setRawMode(false);
      process.stderr.write('\nCancelled.\n');
      process.exit(130);
    }
    if (char === '\r' || char === '\n') {
      finish();
      return;
    }
    if (char === '\u007f' || char === '\b') {
      password = password.slice(0, -1);
      continue;
    }
    if (char >= ' ') password += char;
  }
});
