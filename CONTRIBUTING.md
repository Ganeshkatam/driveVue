# Contributing

Thanks for considering a contribution to driveVue.

## Current state

driveVue is at the project-foundation stage. The architecture and roadmap are planning documents; a functioning Android application has not yet been committed.

## Development principles

- Keep domain logic independent of Android UI and provider SDKs.
- Use Kotlin coroutines and structured concurrency for asynchronous work.
- Make cancellation and lifecycle ownership explicit.
- Keep secrets out of source control and logs.
- Validate external data and handle pagination, rate limits, and expired authorization.
- Add tests for new behavior and regression fixes.
- Keep pull requests focused and document trade-offs.

## Pull requests

Include the problem being solved, implementation approach, relevant tests, device/API-level coverage, and any security or privacy implications. Do not include credentials, private media, or unredacted provider responses.
