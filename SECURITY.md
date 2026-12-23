# Security Policy

The security and privacy of Ciel users matter. Please report suspected vulnerabilities privately
so they can be assessed before technical details are made public.

## Reporting a vulnerability

- Check the repository's **Security** tab for the private vulnerability reporting option.
  Use it when it is available.
- If private reporting is not enabled, contact the repository maintainer through the
  [maintainer's GitHub profile](https://github.com/diimhaze). Do not publish an exploitable
  vulnerability in a public issue, discussion, pull request or social post.
- Include the affected version or commit, device and Android version, the steps needed to
  reproduce the problem, and a description of its possible impact.

Do not include passwords, access tokens, API keys, OAuth secrets, signing keys, private messages,
or other personal information in a report. Redact credentials and account data from logs,
screenshots and recordings.

## Scope

This policy covers the Ciel Android and Android TV applications, shared Kotlin code, native
components, build and release workflows, and integrations implemented in this repository.

Ciel uses third-party music providers, Android platform APIs and external services. Issues in an
external provider or library may also need to be reported to its maintainer.

When testing account, pairing, network, Bluetooth, casting or file-transfer features, use only
accounts, devices and networks you own or are authorised to assess. Do not attempt to access
another person's account or data.

## Supported versions

Please reproduce reports on the latest available release or the current `main` branch when
possible. Older versions may not receive fixes.

There is no guaranteed response or remediation time. The maintainer will review reports and may
request additional details before deciding on a fix or disclosure date.

## User precautions

- Install APKs from the project's official
  [GitHub Releases](https://github.com/diimhaze/Ciel/releases).
- Keep Android, Android TV and Ciel up to date.
- Never share passwords, session tokens, API keys or signing credentials.
- Do not commit `local.properties`, `keystore.properties`, keystores, OAuth client files or
  generated secret-bearing configuration.
- Review requested permissions and connected-device pairings before approving them.
