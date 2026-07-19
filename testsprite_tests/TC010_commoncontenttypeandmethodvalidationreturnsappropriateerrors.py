import requests
import json

base_url = "http://localhost:8090"
timeout_seconds = 30

def test_common_content_type_and_method_validation_returns_appropriate_errors():
    # Prepare endpoints and methods to test
    endpoints_to_test = [
        # From PRD endpoints
        {"method": "GET", "path": "/health", "auth": False},
        {"method": "POST", "path": "/api/v1/recipes/generate", "auth": True},
        {"method": "POST", "path": "/api/v1/ingredients/recognize", "auth": True},
    ]

    headers = {}
    api_key = "dev-mock-key"

    # 1) Test 415 Unsupported Media Type when Content-Type is not application/json for POST endpoints
    for ep in endpoints_to_test:
        if ep["method"] == "POST":
            url = base_url + ep["path"]
            hdr = {"Content-Type": "text/plain"}
            if ep["auth"]:
                hdr["X-API-Key"] = api_key
            # Send request with wrong Content-Type and proper method
            try:
                response = requests.post(url, headers=hdr, data="{}", timeout=timeout_seconds)
            except Exception as e:
                assert False, f"Request failed for 415 test: {e}"
            assert response.status_code == 415, f"Expected 415 for Content-Type test at {url}, got {response.status_code}"
            try:
                error_obj = response.json().get("error", {})
                assert error_obj.get("code") == "UNSUPPORTED_MEDIA_TYPE"
            except Exception:
                assert False, f"Response JSON error code missing or malformed at {url} for 415 test"

    # 2) Test 400 Invalid JSON for malformed JSON body on POST endpoints that accept JSON
    malformed_json = "{ this is : not valid JSON }"
    for ep in endpoints_to_test:
        if ep["method"] == "POST":
            url = base_url + ep["path"]
            hdr = {"Content-Type": "application/json"}
            if ep["auth"]:
                hdr["X-API-Key"] = api_key
            try:
                response = requests.post(url, headers=hdr, data=malformed_json, timeout=timeout_seconds)
            except Exception as e:
                assert False, f"Request failed for 400 Invalid JSON test: {e}"
            assert response.status_code == 400, f"Expected 400 for invalid JSON at {url}, got {response.status_code}"
            try:
                error_obj = response.json().get("error", {})
                assert error_obj.get("code") == "INVALID_JSON"
            except Exception:
                assert False, f"Response JSON error code missing or malformed at {url} for 400 test"

    # 3) Test 405 Method Not Allowed for wrong HTTP methods
    # We invert the method per endpoint and test other common methods that are not allowed
    methods_to_test = ["GET", "POST", "PUT", "DELETE", "PATCH"]
    for ep in endpoints_to_test:
        correct_method = ep["method"]
        url = base_url + ep["path"]
        for test_method in methods_to_test:
            if test_method != correct_method:
                hdr = {}
                if test_method in ["POST", "PUT", "PATCH"]:
                    hdr["Content-Type"] = "application/json"
                if ep["auth"]:
                    hdr["X-API-Key"] = api_key
                try:
                    if test_method == "GET":
                        response = requests.get(url, headers=hdr, timeout=timeout_seconds)
                    elif test_method == "POST":
                        response = requests.post(url, headers=hdr, json={}, timeout=timeout_seconds)
                    elif test_method == "PUT":
                        response = requests.put(url, headers=hdr, json={}, timeout=timeout_seconds)
                    elif test_method == "DELETE":
                        response = requests.delete(url, headers=hdr, timeout=timeout_seconds)
                    elif test_method == "PATCH":
                        response = requests.patch(url, headers=hdr, json={}, timeout=timeout_seconds)
                    else:
                        continue
                except Exception as e:
                    assert False, f"Request failed for 405 test at {url} with method {test_method}: {e}"
                assert response.status_code == 405, f"Expected 405 at {url} with method {test_method}, got {response.status_code}"
                try:
                    error_obj = response.json().get("error", {})
                    # The PRD does not specify exact error code for 405 - just error shape
                    assert "code" in error_obj
                except Exception:
                    assert False, f"Response JSON error missing or malformed at {url} with method {test_method} for 405 test"

    # 4) Test 404 Not Found for unknown routes
    unknown_paths = ["/api/v1/unknownroute", "/notfound", "/api/v1/ingredients/nonexistent"]
    for path in unknown_paths:
        url = base_url + path
        hdr = {"Content-Type": "application/json"}
        # Use GET (most common) with auth header for /api/v1 routes to bypass auth error if relevant
        if path.startswith("/api/v1/"):
            hdr["X-API-Key"] = api_key
        try:
            response = requests.get(url, headers=hdr, timeout=timeout_seconds)
        except Exception as e:
            assert False, f"Request failed for 404 test at {url}: {e}"
        assert response.status_code == 404, f"Expected 404 at {url}, got {response.status_code}"
        try:
            error_obj = response.json().get("error", {})
            assert "code" in error_obj
        except Exception:
            assert False, f"Response JSON error missing or malformed at {url} for 404 test"

test_common_content_type_and_method_validation_returns_appropriate_errors()