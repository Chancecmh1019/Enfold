"""Read-only desktop companion for local Enfold collection exports."""
from pathlib import Path
from zipfile import ZipFile
import tkinter as tk
from tkinter import filedialog, ttk, messagebox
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


def main():
    root = tk.Tk()
    root.title("Enfold   /   Desktop")
    root.geometry("860x580")
    root.minsize(540, 380)
    state = {"path": None, "items": [], "collections": []}
    content = ttk.Frame(root, padding=20)
    content.pack(fill="both", expand=True)
    content.columnconfigure(0, weight=1)
    content.rowconfigure(5, weight=1)
    lang = tk.BooleanVar(value=True)
    texts = []

    def label(widget, en, zh):
        texts.append((widget, en, zh))
        return widget

    def update():
        for widget, en, zh in texts:
            widget.configure(text=zh if lang.get() else en)

    def error():
        messagebox.showerror("Enfold", "請選擇 Enfold 摘錄 JSON 或未加密的收藏集備份（ZIP 第 4 至 6 版）。"
                             if lang.get() else "Choose an Enfold excerpt JSON or plaintext collection ZIP (4, 5, or 6).")

    def load():
        picked = filedialog.askopenfilename(filetypes=[("Enfold excerpt JSON", "*.json"), ("Collection ZIP", "*.zip")])
        if not picked:
            return
        state.update(path=Path(picked), collections=[], items=[])
        cid.set("")
        query.set("")
        box.set("")
        box["values"] = ()
        display()
        try:
            choices = collections(state["path"])
            if not choices:
                raise ValueError()
            state["collections"] = choices
            box["values"] = [f"{i+1}   {c[0]}" for i, c in enumerate(choices)]
            box.current(0)
            select()
        except Exception:
            error()

    def select(*_):
        state["items"] = []
        try:
            cid.set(state["collections"][box.current()][1])
            _, state["items"] = read_source(state["path"], cid.get())
        except Exception:
            error()
        display()

    def display(*_):
        view.configure(state="normal")
        view.delete("1.0", "end")
        for item in state["items"]:
            if query.get().casefold() in (item["title"] + " " + item["excerpt"]).casefold():
                view.insert("end", item["title"]+"\n", "title")
                view.insert("end", item["excerpt"]+"\n")
                view.insert("end", item["id"]+"\n\n", "id")
        view.configure(state="disabled")

    bar = ttk.Frame(content)
    bar.grid(row=0, sticky="ew")
    label(ttk.Button(bar, command=load), "Open local export", "開啟本機匯出檔").pack(side="left")
    ttk.Checkbutton(bar, text="繁體中文", variable=lang, command=update).pack(side="right")
    box = ttk.Combobox(content, state="readonly")
    box.grid(row=1, sticky="ew", pady=8)
    box.bind("<<ComboboxSelected>>", select)
    cid, query = tk.StringVar(), tk.StringVar()
    ttk.Entry(content, textvariable=cid, state="readonly").grid(row=2, sticky="ew")
    label(ttk.Label(content), "Search opted-in excerpts only", "搜尋已允許桌面預覽的片段").grid(row=3, sticky="w", pady=6)
    ttk.Entry(content, textvariable=query).grid(row=4, sticky="ew")
    query.trace_add("write", display)
    view = tk.Text(content, wrap="word", padx=18, pady=16, bg="#fffaf6", fg="#261c19", borderwidth=0)
    view.grid(row=5, sticky="nsew", pady=10)
    view.tag_configure("title", foreground="#993b28", spacing3=6)
    view.tag_configure("id", foreground="#66564e")
    display()
    update()
    root.mainloop()


if __name__ == "__main__":
    main()
