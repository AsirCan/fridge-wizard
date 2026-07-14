import requests
import json

BASE_URL = "http://localhost:8090"
API_KEY = "dev-mock-key"
TIMEOUT = 30

headers_json = {
    "Content-Type": "application/json",
    "X-API-Key": API_KEY
}
headers_wrong_content_type = {
    "Content-Type": "text/plain",
    "X-API-Key": API_KEY
}
malformed_json = '{"ingredients": [ {"name": "Milk", "quantity": 1 }'  # Missing closing ]}

def test_common_content_type_and_method_validation_returns_appropriate_errors():
    # Define endpoints and their allowed methods
    endpoints = [
        {"path": "/health", "methods": ["GET"], "auth": False},
        {"path": "/api/v1/recipes/generate", "methods": ["POST"], "auth": True,
         "valid_body": {
             "ingredients": [{"name": "Milk"}],
             "language": "en",
             "servings": 1
         }},
        {"path": "/api/v1/ingredients/recognize", "methods": ["POST"], "auth": True,
         "valid_body": {
             "imageBase64": "ZHVtbXlkYXRhZm9yYmFzZTY0",  # dummy valid base64
         }},
    ]

    # 1) Test 415 UNSUPPORTED_MEDIA_TYPE when Content-Type is not application/json

    for ep in endpoints:
        url = BASE_URL + ep["path"]
        headers = headers_wrong_content_type.copy()
        # Add auth header if required
        if ep.get("auth", False):
            headers["X-API-Key"] = API_KEY
        # Use valid JSON body or empty for GET
        if "POST" in ep["methods"]:
            body = ep.get("valid_body", {})
            try:
                resp = requests.post(url, headers=headers, json=body, timeout=TIMEOUT)
            except Exception as e:
                assert False, f"Request to {url} with wrong Content-Type failed: {e}"
            assert resp.status_code == 415, f"{url} expected 415 for wrong Content-Type but got {resp.status_code}"
            try:
                err = resp.json()
                assert "error" in err and "code" in err["error"], f"{url} 415 response body missing error code"
                assert err["error"]["code"] == "UNSUPPORTED_MEDIA_TYPE", f"{url} 415 error code mismatch"
            except Exception:
                assert False, f"{url} 415 response not valid JSON or missing expected fields"

        elif "GET" in ep["methods"]:
            try:
                resp = requests.get(url, headers=headers, timeout=TIMEOUT)
            except Exception as e:
                assert False, f"Request to {url} with wrong Content-Type failed: {e}"
            # GET /health has no Content-Type requirement, so 415 may not apply.
            # According to common rules, Content-Type must be application/json otherwise 415
            # But for GET requests with no body, likely no content-type header is needed.
            # So let's test anyway. Expect 415 if Content-Type is set to wrong.
            if resp.status_code == 415:
                try:
                    err = resp.json()
                    assert "error" in err and "code" in err["error"], f"{url} 415 response body missing error code"
                    assert err["error"]["code"] == "UNSUPPORTED_MEDIA_TYPE", f"{url} 415 error code mismatch"
                except Exception:
                    assert False, f"{url} 415 response not valid JSON or missing expected fields"
            else:
                # If not 415, expect success status (e.g. 200)
                assert resp.status_code == 200, f"{url} expected 415 or 200 but got {resp.status_code}"

    # 2) Test 400 INVALID_JSON for malformed JSON body on POST endpoints

    for ep in endpoints:
        if "POST" not in ep["methods"]:
            continue
        url = BASE_URL + ep["path"]
        headers = {
            "Content-Type": "application/json",
            "X-API-Key": API_KEY
        }
        try:
            resp = requests.post(url, headers=headers, data=malformed_json, timeout=TIMEOUT)
        except Exception as e:
            assert False, f"Request to {url} with malformed JSON failed: {e}"
        assert resp.status_code == 400, f"{url} expected 400 for malformed JSON but got {resp.status_code}"
        try:
            err = resp.json()
            assert "error" in err and "code" in err["error"], f"{url} 400 response missing error code"
            assert err["error"]["code"] == "INVALID_JSON", f"{url} 400 error code mismatch"
        except Exception:
            assert False, f"{url} 400 response not valid JSON or missing expected fields"

    # 3) Test 405 METHOD_NOT_ALLOWED for wrong HTTP methods

    # All endpoints and their allowed methods, test other methods and expect 405
    common_methods = ["GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS", "HEAD"]
    for ep in endpoints:
        url = BASE_URL + ep["path"]
        allowed = ep["methods"]
        for method in common_methods:
            if method in allowed:
                continue
            headers = {}
            if ep.get("auth", False):
                headers["X-API-Key"] = API_KEY
            if method in ["POST", "PUT", "PATCH"]:
                headers["Content-Type"] = "application/json"
                data = json.dumps(ep.get("valid_body", {}))
            else:
                data = None
            req_func = getattr(requests, method.lower(), None)
            if req_func is None:
                # skip methods not supported by requests lib
                continue
            try:
                if method in ["POST", "PUT", "PATCH"]:
                    resp = req_func(url, headers=headers, data=data, timeout=TIMEOUT)
                else:
                    resp = req_func(url, headers=headers, timeout=TIMEOUT)
            except Exception as e:
                assert False, f"{method} request to {url} failed: {e}"
            assert resp.status_code == 405, f"{method} to {url} expected 405 but got {resp.status_code}"
            # For HEAD request, response body is expected to be empty per HTTP spec
            if method == "HEAD":
                continue
            try:
                err = resp.json()
                assert "error" in err and "code" in err["error"], f"{method} to {url} 405 response missing error code"
                assert err["error"]["code"] == "METHOD_NOT_ALLOWED", f"{method} to {url} 405 error code mismatch"
            except Exception:
                assert False, f"{method} to {url} 405 response not valid JSON or missing expected fields"

    # 4) Test 404 NOT_FOUND for unknown routes
    unknown_paths = [
        "/api/v1/nonexistent",
        "/randompath123",
        "/api/v1/ingredients/999999999999999999999",
        "/health/notexists"
    ]
    for path in unknown_paths:
        url = BASE_URL + path
        headers = {"Content-Type": "application/json"}
        # Add auth header only if path starts with /api/v1 (guess)
        if path.startswith("/api/v1"):
            headers["X-API-Key"] = API_KEY
        try:
            resp = requests.get(url, headers=headers, timeout=TIMEOUT)
        except Exception as e:
            assert False, f"GET request to unknown route {url} failed: {e}"
        assert resp.status_code == 404, f"GET to unknown route {url} expected 404 but got {resp.status_code}"
        try:
            err = resp.json()
            assert "error" in err and "code" in err["error"], f"Unknown route {url} 404 response missing error code"
            assert err["error"]["code"] == "NOT_FOUND", f"Unknown route {url} 404 error code mismatch"
        except Exception:
            assert False, f"Unknown route {url} 404 response not valid JSON or missing expected fields"

        # Also test POST to unknown route
        try:
            resp_post = requests.post(url, headers=headers, json={}, timeout=TIMEOUT)
        except Exception as e:
            assert False, f"POST request to unknown route {url} failed: {e}"
        assert resp_post.status_code == 404, f"POST to unknown route {url} expected 404 but got {resp_post.status_code}"
        try:
            err = resp_post.json()
            assert "error" in err and "code" in err["error"], f"Unknown route {url} POST 404 missing error code"
            assert err["error"]["code"] == "NOT_FOUND", f"Unknown route {url} POST 404 error code mismatch"
        except Exception:
            assert False, f"Unknown route {url} POST 404 response not valid JSON or missing expected fields"

test_common_content_type_and_method_validation_returns_appropriate_errors()
