# Preset system

## Approved scope
Optional curated community presets (Yokoffing and Khanh), variants, custom presets, JSON import/export, preview and selective application, version checks and rollback. No community marketplace or automatic scheduled application.

Sources:
- https://github.com/yokoffing/NextDNS-Config — security/privacy guidance emphasizing useful filtering without excessive breakage.
- https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget — home/office guidance with different recommendations by use case; CC BY 4.0 reported by repository.
Neither source is a guaranteed machine-readable NextDNS API contract. Create independently structured manifests, pin upstream commit IDs, verify licenses for copied/adapted content, give credit and indicate modifications. Yokoffing license must be verified before redistributing derived content; do not assume it. Do not automatically scrape a changing README. Do not claim endorsement or guaranteed zero breakage.

## Manifest (illustrative custom synthetic example; NOT upstream preset)
```json
{
  "schemaVersion": 1,
  "id": "example-custom",
  "revision": "1.0.0",
  "title": "Example",
  "source": {"kind":"custom","url":null,"commit":null,"license":null},
  "variant": "default",
  "operations": [
    {"kind":"set","path":"security.threatIntelligenceFeeds","value":true},
    {"kind":"addCatalog","collection":"privacy.blocklists","id":"nextdns-recommended"}
  ]
}
```
Operations allowlisted: set supported field, add/remove selected catalog/domain, replace selection only explicit, add/delete rewrite only deliberate; schema validates fields, types, limits and conflicts. Unspecified fields remain unchanged, never fill defaults. Membership, profile deletion/rename, log clearing, IP update token and credentials excluded. Logging location/recreation changes promoted to high-risk. Never fetch arbitrary source URL from imported manifest; provenance shown as text.

## Mapping procedure
For each source revision make a table: original recommendation (paraphrase), exact API path/field/catalog ID, variant, action vs skip, risk, verification status. Yokoffing retired fields (Google Safe Browsing, legacy DGA/IDN/typosquatting) cannot be applied as live toggles; manual TLD goes to denylist. Khanh split recommendations must become explicit variants, not one global state. Verify IDs with official catalogs, resolve ambiguous or unavailable values by skipping with reason. Source revisions, complete mapped manifests and licenses are implementation deliverables; not claimed complete in this spec.

## Update and apply
Use HTTPS project-owned release manifest with known origin, checksum per version; consider signed manifest and pinned public key design before release. Download via separate no-auth client, validate before display. No automatic code/config execution; show new version, changelog, attribution and user consent. Local stored custom revisions unaffected.
Load current profile and role -> compute semantic diff -> user selects operations, see blocked/skipped fields and adverse effects -> snapshot -> re-fetch to detect conflict -> apply -> verify each result -> report. Rollback only for supported settings after fresh diff; cannot resurrect erased logs, membership state or deleted profiles. Never overwrite concurrent remote edits silently. Imports remain drafts until confirmed.
