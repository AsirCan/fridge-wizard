import base64
import requests
import json

def test_post_api_v1_ingredients_recognize_valid_image_returns_candidates():
    url = "http://localhost:8090/api/v1/ingredients/recognize"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json"
    }
    # A small valid base64 encoded PNG (1x1 px transparent pixel) to keep payload minimal and valid
    base64_image = (
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR4nGNgYAAAAAMAAWgmWQ0AAAAASUVORK5CYII="
    )
    # Optional language parameter to test localization (using 'tr' to test localized names)
    payload = {
        "imageBase64": base64_image,
        "language": "tr"
    }

    try:
        response = requests.post(url, headers=headers, json=payload, timeout=30)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    # Assert status code 200
    assert response.status_code == 200, f"Expected 200 OK but got {response.status_code}"

    try:
        data = response.json()
    except json.JSONDecodeError:
        assert False, "Response is not a valid JSON"

    # Validate schemaVersion and imageRetention fields
    assert "schemaVersion" in data, "Missing schemaVersion in response"
    assert data["schemaVersion"] == "recognition-v1", f"Expected schemaVersion 'recognition-v1' but got {data['schemaVersion']}"
    assert "imageRetention" in data, "Missing imageRetention in response"
    assert data["imageRetention"] == "not-stored", f"Expected imageRetention 'not-stored' but got {data['imageRetention']}"
    assert "generatedAt" in data, "Missing generatedAt in response (ISO8601 timestamp expected)"

    # Validate candidates array exists and is a list
    assert "candidates" in data, "Missing candidates array in response"
    candidates = data["candidates"]
    assert isinstance(candidates, list), "candidates is not a list"

    for candidate in candidates:
        # Validate each candidate has required fields
        assert "ingredientId" in candidate, "Candidate missing ingredientId"
        assert isinstance(candidate["ingredientId"], (str, int)), "ingredientId must be string or int"
        assert "displayName" in candidate, "Candidate missing displayName"
        assert isinstance(candidate["displayName"], str), "displayName must be string"
        assert "rawName" in candidate, "Candidate missing rawName"
        assert isinstance(candidate["rawName"], str), "rawName must be string"
        assert "category" in candidate, "Candidate missing category"
        assert isinstance(candidate["category"], str), "category must be string"
        assert "confidence" in candidate, "Candidate missing confidence"
        confidence = candidate["confidence"]
        assert isinstance(confidence, (int, float)), "confidence must be number"
        assert 0.0 <= confidence <= 1.0, f"confidence {confidence} out of range 0..1"
        # lowConfidence flag must be True if confidence < 0.6, else False
        assert "lowConfidence" in candidate, "Candidate missing lowConfidence flag"
        low_confidence = candidate["lowConfidence"]
        assert isinstance(low_confidence, bool), "lowConfidence must be boolean"
        assert low_confidence == (confidence < 0.6), f"lowConfidence flag incorrect for confidence={confidence}"
        # estimatedQuantity and estimatedUnit can be present, no strict validation here
        # source must be 'image'
        assert candidate.get("source") == "image", f"source must be 'image' but got {candidate.get('source')}"
        # userVerified must be False
        assert candidate.get("userVerified") is False, "userVerified must be False"

if __name__ != "__main__":
    test_post_api_v1_ingredients_recognize_valid_image_returns_candidates()