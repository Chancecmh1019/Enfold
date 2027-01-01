"""Projections of an explicitly approved local excerpt scope. No transport."""
from uuid import UUID


OPERATIONS = ("search", "list", "excerpt")
PAGE_SIZE = 10


def require(value):
    if not value:
        raise ValueError("Invalid scoped request")


def project(items, operation, arguments):
    require(type(items) is list and len(items) <= 1000 and type(arguments) is dict)
    allowed = {}
    for item in items:
        require(type(item) is dict and set(item) == {"id", "title", "excerpt", "field", "span"})
        key, title, text = item["id"], item["title"], item["excerpt"]
        require(type(key) is str and str(UUID(key)) == key and key not in allowed)
        require(type(title) is str and len(title) <= 160)
        require(type(text) is str and len(text) <= 240 and item["field"] in ("text", "ocr"))
        require(type(item["span"]) is list and all(type(x) is int for x in item["span"]))
        require(item["span"] == [0, len(text)])
        allowed[key] = item
    if operation == "search":
        require(set(arguments) == {"query"})
        query = arguments["query"]
        require(type(query) is str and 1 <= len(query) <= 120 and query.strip())
        folded = query.casefold()
        return [item for item in items if folded in (item["title"] + " " + item["excerpt"]).casefold()][:PAGE_SIZE]
    if operation == "list":
        require(set(arguments) == {"offset"})
        offset = arguments["offset"]
        require(type(offset) is int and 0 <= offset <= len(items))
        return [dict(id=i["id"], title=i["title"]) for i in items[offset:offset + PAGE_SIZE]]
    require(operation == "excerpt" and set(arguments) == {"id"})
    key = arguments["id"]
    require(type(key) is str and key in allowed)
    selected = allowed[key]
    text = selected["excerpt"]
    return [dict(id=key, excerpt=text, field=selected["field"], codePoints=[0, len(text)],
                 utf16=[0, len(text.encode("utf-16-le")) // 2])]


def query(load_approved, operation, arguments, audit):
    """The caller supplies a freshly authorized scope with explicit operation consent."""
    rows = load_approved(operation)
    result = project(rows, operation, arguments)
    audit(operation, len(result))
    if load_approved(operation) != rows:
        raise PermissionError("Scope changed")
    return result
