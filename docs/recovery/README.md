# Enfold source recovery

The first recovery commit preserves the exact file tree obtained by applying the
archived 226609f patch series to 780b65c. Its tree SHA is
`df09e06c01c1b3ad136f5cef099050acbe6ab686`. This is not the source tree of the
later ff79b67 APK. The shipped APK is not a substitute for a source backup.

- `realigned-opencc.mbox` is the preserved experimental source patch series.
  It has an intermediate base that was not present on GitHub. Do not apply it
  wholesale to this branch. It is not the production model choice.
- `dock-shape.patch` is retained as a record of the standalone restore patch
  for the earlier experimental dock. The recovered application code implements
  the rounded six-sided face directly.
- Unrecovered in this revision: the exact newer build tree, hold-to-record
  implementation, floating inbox filters, and generated detail tables, maps and
  source-linked dates/actions. Do not represent these as implemented or tested
  by this recovery.

Keep signing keys, model weights, user captures, and APKs out of Git. Do not
release a test build until its source commit is present on the remote and a
fresh checkout can be verified against that commit. Keep release signing on main.
