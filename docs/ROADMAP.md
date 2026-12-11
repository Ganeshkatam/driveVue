# Roadmap

This roadmap describes intended work. Items are not complete until implemented and tested.

## Phase 0 — Product and API validation

- [ ] Confirm Android TV and Fire TV minimum OS targets.
- [ ] Verify current Google Drive OAuth scopes and media delivery options.
- [ ] Confirm TMDB API terms, attribution, and key handling.
- [ ] Define supported media types and playback expectations.
- [ ] Decide whether the phone companion is needed for the first release.
- [ ] Write a threat model for OAuth and LAN pairing.

## Phase 1 — Android foundation

- [ ] Create Gradle Kotlin DSL project and version catalog.
- [ ] Add TV application module and Compose for TV navigation shell.
- [ ] Add dependency injection and typed configuration.
- [ ] Add Room database and migration tests.
- [ ] Add CI for formatting, static analysis, and unit tests.

## Phase 2 — Drive library

- [ ] Implement Google authorization with least-privilege scopes.
- [ ] Implement paginated Drive listing.
- [ ] Normalize Drive items into domain models.
- [ ] Add local library cache and incremental refresh.
- [ ] Add loading, empty, permission, and network error states.

## Phase 3 — Metadata

- [ ] Implement TMDB client and attribution display.
- [ ] Add conservative title/year matching.
- [ ] Cache metadata and support manual match correction.
- [ ] Add poster and backdrop loading with bounded image caching.

## Phase 4 — Playback

- [ ] Integrate Media3 player.
- [ ] Validate Drive-to-Media3 delivery for each supported format.
- [ ] Implement playback lifecycle and remote transport controls.
- [ ] Add buffering, retry, and unsupported-format UX.
- [ ] Add subtitles/audio-track behavior where supported.

## Phase 5 — Companion and pairing

- [ ] Confirm the security model and authorization flow.
- [ ] Implement explicit, short-lived LAN pairing.
- [ ] Add revoke/unpair and expired-pairing handling.
- [ ] Test on multiple network configurations.

## Phase 6 — Release readiness

- [ ] Test on physical Android TV and Fire TV hardware.
- [ ] Review privacy disclosures and provider terms.
- [ ] Add accessibility and remote-focus QA.
- [ ] Add release signing through protected CI secrets.
- [ ] Document setup, limitations, and supported formats.
