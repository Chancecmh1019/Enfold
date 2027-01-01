"""Socket-free MCP message routing, independent from local scope authorization."""

import json

MODERN = "2026-07-28"
LEGACY = ("2025-11-25", "2025-06-18")
VERSION_KEY = "io.modelcontextprotocol/protocolVersion"
CAPABILITIES_KEY = "io.modelcontextprotocol/clientCapabilities"
SERVER_INFO_KEY = "io.modelcontextprotocol/serverInfo"
SERVER = dict(name="enfold-local", version="0.0.1")


class RpcError(ValueError):
    def __init__(self, code, message, data=None):
        super().__init__(message)
        self.value = dict(code=code, message=message)
        if data is not None:
            self.value["data"] = data


def invalid_params():
    return RpcError(-32602, "Invalid or unauthorized parameters")


def error_response(error, ident=None):
    result = dict(jsonrpc="2.0", error=error.value)
    if ident is not None:
        result["id"] = ident
    return result


def require_only(params, *keys):
    if set(params).difference(keys, ("_meta",)):
        raise invalid_params()


def read_request(line, decode):
    try:
        request = decode(line.decode("utf-8"))
    except (ValueError, RecursionError):
        return error_response(RpcError(-32700, "Parse error"))
    if (type(request) is not dict or request.get("jsonrpc") != "2.0" or type(request.get("method")) is not str
            or ("id" in request and type(request["id"]) not in (str, int))
            or "result" in request or "error" in request):
        ident = request.get("id") if type(request) is dict else None
        return error_response(RpcError(-32600, "Invalid request"), ident if type(ident) in (str, int) else None)
    return request


class Protocol:
    """One local process supports stateless current calls and legacy handshakes."""

    def __init__(self, allowed, describe, call):
        self.allowed = sorted(allowed)
        self.describe = describe
        self.call = call
        self.legacy_phase = "new"

    def response(self, line, decode):
        request = read_request(line, decode)
        if "error" in request:
            return request
        method = request["method"]
        params = request.get("params", {})
        if "id" not in request:
            if method == "notifications/initialized" and self.legacy_phase == "accepted" and type(params) is dict:
                self.legacy_phase = "ready"
            return None
        ident = request["id"]
        try:
            if type(params) is not dict or type(params.get("_meta", {})) is not dict:
                raise invalid_params()
            meta = params.get("_meta", {})
            modern = VERSION_KEY in meta or method == "server/discover"
            if modern:
                version = meta.get(VERSION_KEY)
                if type(version) is not str or len(version) > 64:
                    raise invalid_params()
                if version != MODERN:
                    raise RpcError(-32022, "Unsupported protocol version",
                                   dict(supported=[MODERN, *LEGACY], requested=version))
                if type(meta.get(CAPABILITIES_KEY)) is not dict:
                    raise invalid_params()
                result = self.modern(method, params)
                result.update(resultType="complete", _meta={SERVER_INFO_KEY: SERVER})
            else:
                result = self.legacy(method, params)
            return dict(jsonrpc="2.0", id=ident, result=result)
        except RpcError as error:
            return error_response(error, ident)

    def modern(self, method, params):
        if method == "server/discover":
            require_only(params)
            return dict(supportedVersions=[MODERN, *LEGACY], capabilities={"tools": {}},
                        ttlMs=0, cacheScope="private")
        return self.tools(method, params, modern=True)

    def legacy(self, method, params):
        if method == "initialize":
            if self.legacy_phase != "new":
                raise invalid_params()
            if not params or set(params) == {"_meta"}:
                # Older Enfold integrations omitted all negotiation fields.
                version = LEGACY[-1]
                self.legacy_phase = "ready"
            else:
                version = params.get("protocolVersion")
                client = params.get("clientInfo")
                if (type(version) is not str or type(params.get("capabilities")) is not dict
                        or type(client) is not dict or not all(type(client.get(k)) is str for k in ("name", "version"))):
                    raise invalid_params()
                version = version if version in LEGACY else LEGACY[0]
                self.legacy_phase = "accepted"
            return dict(protocolVersion=version, capabilities={"tools": {"listChanged": False}}, serverInfo=SERVER)
        if method == "ping":
            require_only(params)
            return {}
        if self.legacy_phase != "ready":
            raise RpcError(-32600, "Initialize the legacy connection first")
        return self.tools(method, params, modern=False)

    def tools(self, method, params, *, modern):
        if method == "tools/list":
            require_only(params, "cursor")
            if params.get("cursor") is not None:
                raise invalid_params()
            result = {"tools": [self.describe(name) for name in self.allowed]}
            if modern:
                result.update(ttlMs=0, cacheScope="private")
            return result
        if method == "tools/call":
            require_only(params, "name", "arguments")
            name, args = params.get("name"), params.get("arguments")
            if type(name) is not str or name not in self.allowed or type(args) is not dict:
                raise invalid_params()
            try:
                items = self.call(name, args)
            except (ValueError, AttributeError, TypeError, KeyError, RecursionError):
                raise invalid_params() from None
            result = {"content": [dict(type="text", text=json.dumps(items, ensure_ascii=False))]}
            if modern:
                result["structuredContent"] = {"items": items}
            return result
        raise RpcError(-32601, "Method not found")
