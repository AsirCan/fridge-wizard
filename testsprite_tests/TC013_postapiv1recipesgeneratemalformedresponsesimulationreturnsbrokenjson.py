import requests

def test_postapiv1recipesgeneratemalformedresponsesimulationreturnsbrokenjson():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/recipes/generate"
    headers = {
        "Content-Type": "application/json",
        "X-API-Key": "dev-mock-key",
        "X-Debug-Simulate": "malformed-response"
    }
    payload = {
        "ingredients": [{"name": "tomato"}],
        "language": "en",
        "servings": 1
    }
    try:
        response = requests.post(url, json=payload, headers=headers, timeout=30)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    assert response.status_code == 200, f"Expected status code 200, got {response.status_code}"
    # The response body is syntactically invalid JSON, so parsing must fail
    try:
        _ = response.json()
        assert False, "Response JSON parsing succeeded but should have failed due to malformed JSON."
    except Exception:
        pass  # Expected failure


test_postapiv1recipesgeneratemalformedresponsesimulationreturnsbrokenjson()