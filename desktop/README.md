# Enfold desktop viewer

The desktop viewer reads local, opt-in excerpt JSON and unencrypted collection
backups (ZIP 4 to 6). It does not connect to Android, alter the export, open
network links, or share snippets by itself. The command-line MCP grant, serve,
and revoke workflow remains separate.

## Launch

Install Python 3 with Tk support, then run:

```sh
python3 desktop/viewer.py
```

Open an export before selecting and searching a collection. The copy button
copies only the collection ID when requested. Close clears the current display.
At wide desktop sizes, collection controls are beside the reading pane. At
narrow sizes, the same controls move above it without resetting the query.
Reading lines retain a bounded width even when the window is maximized.

- `Ctrl+O`: open a local export.
- `Ctrl+F`: focus search when an export is open.
- `Ctrl+W`: close the current export, not the application.
- On macOS, the Command equivalents are also bound. Native behavior is not
  certified on macOS or Windows by the Linux CI.
- Tab moves between the standard controls; use the native collection picker and
  the reading pane's scrollbar.

## Verification

```sh
python3 -B desktop/test_enfold.py
xvfb-run -a --server-args="-screen 0 1440x900x24" python3 -B desktop/test_viewer.py
```

The graphical check opens real synthetic JSON and ZIP exports with the local
reader. It exercises windowed and maximized-like sizes, a narrow window,
keyboard focus, search state, private/expired data omission, language changes,
the explicit clipboard action, malformed-file feedback, and closing an export.
It does not verify physical monitors or OS-native Windows/macOS behavior.
