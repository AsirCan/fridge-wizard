import requests

def test_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/recipes/generate"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json"
    }
    timeout = 30

    test_cases = [
        # empty ingredients
        ({"ingredients": [], "language": "en", "servings": 2}, "EMPTY_INGREDIENTS"),
        # too many ingredients (51)
        ({"ingredients": [{"name": "ing"+str(i)} for i in range(51)], "language": "en", "servings": 2}, "TOO_MANY_INGREDIENTS"),
        # invalid ingredient name empty
        ({"ingredients": [{"name": ""}], "language": "en", "servings": 2}, "INVALID_INGREDIENT_NAME"),
        # invalid ingredient name too long (>80 chars)
        ({"ingredients": [{"name": "x"*81}], "language": "en", "servings": 2}, "INVALID_INGREDIENT_NAME"),
        # negative quantity zero
        ({"ingredients": [{"name": "tomato", "quantity": 0}], "language": "en", "servings": 2}, "NEGATIVE_QUANTITY"),
        # negative quantity negative
        ({"ingredients": [{"name": "tomato", "quantity": -1}], "language": "en", "servings": 2}, "NEGATIVE_QUANTITY"),
        # negative quantity not a number (string)
        ({"ingredients": [{"name": "tomato", "quantity": "a"}], "language": "en", "servings": 2}, "NEGATIVE_QUANTITY"),
        # unknown unit
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kutu"}], "language": "en", "servings": 2}, "UNKNOWN_UNIT"),
        # unsupported language
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "fr", "servings": 2}, "UNSUPPORTED_LANGUAGE"),
        # invalid servings less than 1
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 0}, "INVALID_SERVINGS"),
        # invalid servings greater than 12
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 13}, "INVALID_SERVINGS"),
        # invalid servings not integer (float)
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 1.5}, "INVALID_SERVINGS"),
        # invalid servings not integer (string)
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": "two"}, "INVALID_SERVINGS"),
        # invalid maxTimeMinutes below 5
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 2, "maxTimeMinutes": 4}, "INVALID_MAX_TIME"),
        # invalid maxTimeMinutes above 480
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 2, "maxTimeMinutes": 481}, "INVALID_MAX_TIME"),
        # invalid maxTimeMinutes not integer (float)
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 2, "maxTimeMinutes": 30.5}, "INVALID_MAX_TIME"),
        # invalid maxTimeMinutes not integer (string)
        ({"ingredients": [{"name": "tomato", "quantity": 1, "unit": "kg"}], "language": "en", "servings": 2, "maxTimeMinutes": "thirty"}, "INVALID_MAX_TIME"),
    ]

    for payload, expected_error_code in test_cases:
        try:
            response = requests.post(url, headers=headers, json=payload, timeout=timeout)
        except requests.RequestException as e:
            assert False, f"Request failed unexpectedly: {e}"
        assert response.status_code == 400, f"Expected 400 status code for payload {payload}, got {response.status_code}"
        try:
            body = response.json()
        except Exception as e:
            assert False, f"Response not valid JSON for payload {payload}: {e}"
        assert "error" in body, f"Response body missing 'error' key for payload {payload}"
        error = body["error"]
        assert "code" in error, f"Error object missing 'code' key for payload {payload}"
        assert error["code"] == expected_error_code, f"Expected error code '{expected_error_code}', got '{error['code']}' for payload {payload}"

test_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors()