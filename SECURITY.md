# Security Policy

## Reporting a vulnerability

Do not disclose suspected vulnerabilities in public issues. Contact the repository owner privately through GitHub's security advisory/reporting workflow when available.

## Sensitive data

Never commit:

- Google OAuth client secrets or private keys.
- Access tokens, refresh tokens, or authorization headers.
- TMDB keys or other service credentials.
- Android signing keys, keystores, or passwords.
- Private Drive file contents, identifying filenames, or personal account data.

## Security expectations

- Use least-privilege OAuth scopes.
- Treat provider responses and filenames as untrusted input.
- Use HTTPS for remote API access.
- Redact credentials from logs and crash reports.
- Expire and revoke pairing sessions.
- Review dependency updates and security advisories before release.
