# V10 testing summary

- Verified official VietQR-supported bank BIN for Vietcombank: 970436.
- Source installer `--check` does not change files; `--apply` saves source backups and can run a second time without duplicate edits.
- VCB-only `BankTransferService.isConfigured()` validated by Java 21 compilation with Spring stubs: accepts BIN 970436 + matching Vietcombank label + nonempty receiver; rejects Sacombank, mismatched labels and empty receiving account.
- `.env` configurator replaces all 4 payment settings together, rejects old Sacombank values and invalid account format, keeps unrelated settings and restricts permissions. No real bank account or credentials involved in tests.
- Reference project: base source, plus combination of previously shipped V8 and V9 patches, then V10 (all preflight/apply/idempotence pass).
- Live GitHub Codespace, running Spring Boot server, actual MySQL, real account ownership, real bank QR scan or actual payment: NOT tested. Do not assume the GitHub commit applies automatically to the live Codespace.
