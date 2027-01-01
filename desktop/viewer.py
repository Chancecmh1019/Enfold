"""Read-only desktop companion for local Enfold collection exports."""
from pathlib import Path
import tkinter as tk
from tkinter import filedialog, font, messagebox, ttk
from zipfile import ZipFile

from enfold import lines, read_excerpt_export, read_source, snapshot_manifest


def collections(path):
    if isinstance(path, Path) and path.suffix.lower() == ".json":
        collection, _ = read_excerpt_export(path)
        return [(collection, collection)]
    with ZipFile(path) as archive:
        snapshot_manifest(archive)
        if archive.getinfo("collections.jsonl").file_size > 1048576:
            raise ValueError("Choose a smaller export")
        return [(r["name"], r["id"]) for r in lines(archive, "collections.jsonl")]



class DesktopViewer:
    """Keep native controls in order as the reading area reflows."""

    def __init__(self, root):
        self.root = root
        self.path = None
        self.choices = []
        self.items = []
        self.layout = None
        self.placement = None
        self.texts = []
        self.language = tk.BooleanVar(master=root, value=True)
        self.collection_id = tk.StringVar(master=root)
        self.query = tk.StringVar(master=root)
        self.source_name = tk.StringVar(master=root)
        self.count = tk.StringVar(master=root)
        self.notice = tk.StringVar(master=root)

        base = font.nametofont("TkDefaultFont", root=root)
        self.base_font = base
        self.heading_font = base.copy()
        self.heading_font.configure(size=self._font_size(base, 1.60), weight="bold")
        self.body_font = font.nametofont("TkTextFont", root=root).copy()
        self.body_font.configure(size=self._font_size(base, 1.16))
        self.result_title_font = self.body_font.copy()
        self.result_title_font.configure(weight="bold")
        self.edge = max(12, base.measure("00"))
        self.gap = max(6, self.edge // 2)
        self.wide_threshold = max(720, base.measure("0" * 82) + self.edge * 3)
        self.line_limit = self.body_font.measure("0" * 83)

        screen_width, screen_height = root.winfo_screenwidth(), root.winfo_screenheight()
        root.title("Enfold")
        root.geometry(f"{min(940, int(screen_width * .90))}x{min(640, int(screen_height * .86))}")
        root.minsize(min(380, screen_width), min(368, screen_height))

        self.frame = ttk.Frame(root, padding=self.edge)
        self.frame.pack(fill="both", expand=True)
        self.frame.columnconfigure(0, weight=1)
        self.frame.rowconfigure(3, weight=1)

        ttk.Label(self.frame, text="Enfold", font=self.heading_font).grid(row=0, sticky="w")
        self.toolbar = ttk.Frame(self.frame)
        self.toolbar.grid(row=1, sticky="ew", pady=(self.gap, self.edge))
        self.toolbar.columnconfigure(2, weight=1)
        self.open_button = self._label(ttk.Button(self.toolbar, command=self.open_file),
                                       "Open export", "開啟匯出檔")
        self.open_button.grid(row=0, column=0, sticky="w")
        self.close_button = self._label(ttk.Button(self.toolbar, command=self.close_file),
                                        "Close", "關閉檔案")
        self.close_button.grid(row=0, column=1, sticky="w", padx=(self.gap, 0))
        self.language_button = ttk.Checkbutton(self.toolbar, text="繁體中文", variable=self.language,
                                               command=self._update_language)
        self.language_button.grid(row=0, column=3, sticky="e")

        ttk.Separator(self.frame).grid(row=2, sticky="ew")

        self.body = ttk.Frame(self.frame)
        self.body.grid(row=3, sticky="nsew", pady=(self.edge, self.gap))
        self.filters = ttk.Frame(self.body)
        self.filters.columnconfigure(0, weight=1)
        self.collection_label = self._label(ttk.Label(self.filters), "Collection", "收藏集")
        self.selector = ttk.Combobox(self.filters, state="disabled", width=24)
        self.selector.bind("<<ComboboxSelected>>", self.choose_collection)

        self.id_label = self._label(ttk.Label(self.filters), "Collection ID", "收藏集識別碼")
        self.identifiers = ttk.Frame(self.filters)
        self.identifiers.columnconfigure(0, weight=1)
        self.id_entry = ttk.Entry(self.identifiers, width=10, textvariable=self.collection_id, state="readonly")
        self.id_entry.grid(row=0, column=0, sticky="ew")
        self.copy_button = self._label(ttk.Button(self.identifiers, command=self.copy_id), "Copy", "複製")
        self.copy_button.grid(row=0, column=1, sticky="e", padx=(self.gap, 0))

        self.results = ttk.Frame(self.body)
        self.results.columnconfigure(0, weight=1)
        self.results.rowconfigure(2, weight=1)
        self._label(ttk.Label(self.results), "Search approved excerpts", "搜尋已允許的片段").grid(
            row=0, column=0, sticky="w")
        self.search_entry = ttk.Entry(self.results, textvariable=self.query)
        self.search_entry.grid(row=1, column=0, sticky="ew", pady=(self.gap, self.gap))

        self.reading = ttk.Frame(self.results)
        self.reading.grid(row=2, column=0, sticky="nsew")
        self.reading.columnconfigure(0, weight=1)
        self.reading.rowconfigure(0, weight=1)
        style = ttk.Style(root)
        background = style.lookup("TEntry", "fieldbackground") or style.lookup("TFrame", "background")
        foreground = style.lookup("TEntry", "foreground") or style.lookup("TLabel", "foreground")
        select_bg = style.lookup("TEntry", "selectbackground") or "#28594d"
        select_fg = style.lookup("TEntry", "selectforeground") or "#ffffff"
        palette = {name: value for name, value in {
            "background": background, "foreground": foreground,
            "selectbackground": select_bg, "selectforeground": select_fg,
        }.items() if value}
        self.view = tk.Text(self.reading, wrap="word", width=1, height=1, relief="flat",
                            highlightthickness=1, padx=self.edge, pady=self.edge,
                            takefocus=True, font=self.body_font, **palette)
        self.view.grid(row=0, column=0, sticky="nsew")
        scrollbar = ttk.Scrollbar(self.reading, orient="vertical", command=self.view.yview)
        scrollbar.grid(row=0, column=1, sticky="ns")
        self.view.configure(yscrollcommand=scrollbar.set, state="disabled")
        self.view.tag_configure("title", font=self.result_title_font, spacing3=self.gap)
        self.view.tag_configure("id", font=base, spacing1=self.gap, spacing3=self.edge)
        self.view.bind("<Configure>", self._reading_width)

        self.footer = ttk.Frame(self.frame)
        self.footer.grid(row=4, sticky="ew")
        self.footer.columnconfigure(0, weight=1)
        self.source_label = ttk.Label(self.footer, textvariable=self.source_name, anchor="w")
        self.source_label.grid(row=0, column=0, sticky="ew")
        ttk.Label(self.footer, textvariable=self.count).grid(row=0, column=1, sticky="e", padx=(self.gap, 0))
        self.notice_label = ttk.Label(self.footer, textvariable=self.notice, anchor="w")
        self.notice_label.grid(row=1, column=0, columnspan=2, sticky="ew")
        self.notice_label.grid_remove()

        self.query.trace_add("write", self.display)
        self.body.bind("<Configure>", self._relayout)
        self.filters.bind("<Configure>", lambda _event: self._place_body())
        for accelerator in ("Control", "Command") if root.tk.call("tk", "windowingsystem") == "aqua" else ("Control",):
            root.bind(f"<{accelerator}-o>", self.open_file)
            root.bind(f"<{accelerator}-f>", self.focus_search)
            root.bind(f"<{accelerator}-w>", self.close_file)
        self._relayout()
        self._update_language()
        self.open_button.focus_set()

    @staticmethod
    def _font_size(base, scale):
        size = int(base.cget("size"))
        return (-1 if size < 0 else 1) * max(1, round(abs(size) * scale))

    def _label(self, widget, english, chinese):
        self.texts.append((widget, english, chinese))
        return widget

    def _tr(self, english, chinese):
        return chinese if self.language.get() else english

    def _update_language(self):
        for widget, english, chinese in self.texts:
            widget.configure(text=self._tr(english, chinese))
        if self.path is None:
            self.source_name.set(self._tr("No export open", "尚未開啟匯出檔"))
        self._clear_notice()
        self.display()

    def _clear_notice(self):
        self.notice.set("")
        self.notice_label.grid_remove()

    def _relayout(self, event=None):
        width = self.body.winfo_width() if event is None else event.width
        wide = width >= self.wide_threshold
        if self.layout is not wide:
            self.layout = wide
            self.filters.columnconfigure(1, weight=0 if wide else 1)
            self.collection_label.grid(row=0, column=0, sticky="w")
            self.selector.configure(width=24 if wide else 12)
            self.selector.grid(row=1, column=0, sticky="ew",
                               pady=(self.gap, self.edge if wide else 0),
                               padx=(0, 0 if wide else self.gap))
            self.id_label.grid(row=2 if wide else 0, column=0 if wide else 1, sticky="w")
            self.identifiers.grid(row=3 if wide else 1, column=0 if wide else 1,
                                  sticky="ew", pady=(self.gap, 0))
            self.body.after_idle(self._place_body)
        self._place_body()

    def _place_body(self):
        # Move the existing panes, not a grid row that can unmap the search field.
        width, height = self.body.winfo_width(), self.body.winfo_height()
        if width <= 1 or height <= 1:
            return
        if self.layout:
            rail = min(width // 3, max(self.base_font.measure("0" * 27), self.filters.winfo_reqwidth()))
            x, y = rail + self.edge * 2, 0
        else:
            rail = width
            x, y = 0, self.filters.winfo_reqheight() + self.edge
        placement = self.layout, width, height, rail, x, y
        if self.placement != placement:
            self.placement = placement
            self.filters.place(x=0, y=0, width=rail)
            self.results.place(x=x, y=y, width=max(width - x, 1), height=max(height - y, 1))

    def _reading_width(self, event):
        inset = max(self.edge, (event.width - self.line_limit) // 2)
        if int(self.view.cget("padx")) != inset:
            self.view.configure(padx=inset)
        self._update_source_name()

    def _update_source_name(self):
        if self.path is None:
            return
        name = self.path.name
        limit = max(110, self.footer.winfo_width() - self.base_font.measure("000 / 000") - self.edge)
        # Elide from the middle so the format and the beginning both stay recognizable.
        if self.base_font.measure(name) > limit:
            left, right = len(name) // 2, len(name) // 2
            shortened = name[:left] + "…" + name[right:]
            while left > 1 and self.base_font.measure(shortened) > limit:
                left -= 1
                right += 1
                shortened = name[:left] + "…" + name[right:]
            name = shortened
        if self.source_name.get() != name:
            self.source_name.set(name)

    def _show_error(self):
        messagebox.showerror(
            "Enfold",
            self._tr("Choose an Enfold excerpt JSON or an unencrypted collection ZIP (version 4, 5, or 6).",
                     "請選擇 Enfold 摘錄 JSON，或未加密的收藏集備份（ZIP 第 4 至 6 版）。"),
            parent=self.root,
        )

    def open_file(self, _event=None):
        picked = filedialog.askopenfilename(parent=self.root, filetypes=[
            (self._tr("Enfold excerpt JSON", "Enfold 摘錄 JSON"), "*.json"),
            (self._tr("Collection ZIP", "收藏集備份 ZIP"), "*.zip"),
        ])
        if picked:
            self.load_path(Path(picked))
        return "break"

    def load_path(self, path):
        try:
            choices = collections(path)
            if not choices:
                raise ValueError("No collection in export")
            resolved, items = read_source(path, choices[0][1])
        except Exception:
            self._show_error()
            return False
        self.path, self.choices, self.items = path, choices, items
        self.selector.configure(values=[f"{i + 1}  {name}" for i, (name, _) in enumerate(choices)])
        self.selector.state(["!disabled", "readonly"])
        self.selector.current(0)
        self.collection_id.set(resolved)
        self.query.set("")
        self._clear_notice()
        self._update_source_name()
        self.focus_search()
        return True

    def choose_collection(self, _event=None):
        index = self.selector.current()
        if self.path is None or not 0 <= index < len(self.choices):
            return
        try:
            resolved, items = read_source(self.path, self.choices[index][1])
        except Exception:
            self._show_error()
            # Never leave stale excerpts paired with a different selection.
            index = next((i for i, (_, key) in enumerate(self.choices)
                          if key == self.collection_id.get()), -1)
            if index >= 0:
                self.selector.current(index)
            return
        self.collection_id.set(resolved)
        self.items = items
        self._clear_notice()
        self.display()

    def close_file(self, _event=None):
        self.path, self.choices, self.items = None, [], []
        self.collection_id.set("")
        self.selector.configure(values=())
        self.selector.set("")
        self.selector.state(["disabled", "!readonly"])
        self.query.set("")
        self._update_language()
        self.open_button.focus_set()
        return "break"

    def focus_search(self, _event=None):
        if self.path is not None:
            self.search_entry.focus_set()
            self.search_entry.selection_range(0, "end")
        return "break"

    def copy_id(self):
        if self.collection_id.get():
            self.root.clipboard_clear()
            self.root.clipboard_append(self.collection_id.get())
            self.notice.set(self._tr("Collection ID copied.", "已複製收藏集識別碼。"))
            self.notice_label.grid()

    def display(self, *_):
        opened = self.path is not None
        for control in (self.close_button, self.search_entry, self.copy_button):
            control.state(["!disabled"] if opened else ["disabled"])
        needle = self.query.get().casefold()
        results = [item for item in self.items
                   if needle in (item["title"] + " " + item["excerpt"]).casefold()]
        if not opened:
            summary = self._tr("Read-only", "唯讀預覽")
            empty = self._tr("Open an Enfold export to read its approved excerpts here.",
                             "開啟 Enfold 匯出檔後，即可在此閱讀已允許的片段。")
        else:
            summary = self._tr(f"{len(results)} / {len(self.items)} excerpts", f"{len(results)}／{len(self.items)} 則片段")
            empty = (self._tr("No excerpts match this search.", "找不到符合搜尋條件的片段。") if needle else
                     self._tr("This collection has no approved excerpts.", "此收藏集沒有已允許的片段。"))
        self.count.set(summary)
        first = self.view.yview()[0]
        self.view.configure(state="normal")
        self.view.delete("1.0", "end")
        for item in results:
            self.view.insert("end", item["title"] + "\n", "title")
            self.view.insert("end", item["excerpt"] + "\n")
            self.view.insert("end", item["id"] + "\n\n", "id")
        if not results:
            self.view.insert("end", empty)
        self.view.configure(state="disabled")
        self.view.yview_moveto(0 if needle else min(first, .98))


def main():
    root = tk.Tk()
    DesktopViewer(root)
    root.mainloop()


if __name__ == "__main__":
    main()
