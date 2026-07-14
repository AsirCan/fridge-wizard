import base64
import requests
from datetime import datetime

def test_post_api_v1_ingredients_recognize_valid_image_returns_candidates():
    base_url = "http://localhost:8090"
    endpoint = "/api/v1/ingredients/recognize"
    url = base_url + endpoint
    headers = {
        "Content-Type": "application/json",
        "X-API-Key": "dev-mock-key"
    }
    # Minimal valid base64 image (1x1 px PNG)
    # This is a valid base64 encoded transparent PNG (68 bytes decoded)
    valid_image_base64 = (
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVQ"
        "ImWNgYAAAAAMAAWgmWQ0AAAAASUVORK5CYII="
    )
    payload = {
        "imageBase64": valid_image_base64,
        "language": "en"  # optional, test with 'en'
    }
    timeout = 30

    response = requests.post(url, headers=headers, json=payload, timeout=timeout)
    assert response.status_code == 200, f"Expected 200 OK but got {response.status_code}, body: {response.text}"

    json_resp = response.json()
    # Validate top-level fields
    assert "candidates" in json_resp, "'candidates' field missing in response"
    assert isinstance(json_resp["candidates"], list), "'candidates' is not a list"
    assert "schemaVersion" in json_resp, "'schemaVersion' missing"
    assert json_resp["schemaVersion"] == "recognition-v1", f"Unexpected schemaVersion: {json_resp['schemaVersion']}"
    assert "imageRetention" in json_resp, "'imageRetention' missing"
    assert json_resp["imageRetention"] == "not-stored", f"Unexpected imageRetention: {json_resp['imageRetention']}"
    assert "generatedAt" in json_resp, "'generatedAt' missing"
    # Validate generatedAt is valid ISO8601 datetime
    try:
        datetime.fromisoformat(json_resp["generatedAt"].replace("Z", "+00:00"))
    except Exception as e:
        assert False, f"generatedAt is not valid ISO8601 datetime: {json_resp['generatedAt']}"

    # Validate candidates schema
    for candidate in json_resp["candidates"]:
        assert "ingredientId" in candidate, "candidate missing ingredientId"
        assert isinstance(candidate["ingredientId"], (str, int)), "ingredientId should be string or int"
        assert "displayName" in candidate, "candidate missing displayName"
        assert isinstance(candidate["displayName"], str), "displayName should be string"
        assert "rawName" in candidate, "candidate missing rawName"
        assert isinstance(candidate["rawName"], str), "rawName should be string"
        assert "category" in candidate, "candidate missing category"
        assert isinstance(candidate["category"], str), "category should be string"
        assert "confidence" in candidate, "candidate missing confidence"
        assert isinstance(candidate["confidence"], float), "confidence should be a float"
        assert 0 <= candidate["confidence"] <= 1, "confidence out of range 0..1"
        assert "lowConfidence" in candidate, "candidate missing lowConfidence"
        expected_low_confidence = candidate["confidence"] < 0.6
        assert candidate["lowConfidence"] is expected_low_confidence, "lowConfidence does not match confidence value"
        # estimatedQuantity: optional and can be None or a number
        assert "estimatedQuantity" in candidate, "candidate missing estimatedQuantity"
        eq = candidate["estimatedQuantity"]
        assert eq is None or isinstance(eq, (int, float)), "estimatedQuantity should be number or None"
        # estimatedUnit: optional and can be None or a string
        assert "estimatedUnit" in candidate, "candidate missing estimatedUnit"
        eu = candidate["estimatedUnit"]
        assert eu is None or isinstance(eu, str), "estimatedUnit should be string or None"
        # source must be 'image'
        assert "source" in candidate, "candidate missing source"
        assert candidate["source"] == "image", f"source expected 'image' got '{candidate['source']}'"
        # userVerified must be False
        assert "userVerified" in candidate, "candidate missing userVerified"
        assert candidate["userVerified"] is False, "userVerified expected to be False"

test_post_api_v1_ingredients_recognize_valid_image_returns_candidates()