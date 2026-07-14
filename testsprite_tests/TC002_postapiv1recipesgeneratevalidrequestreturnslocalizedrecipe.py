import requests

def test_post_api_v1_recipes_generate_valid_request_returns_localized_recipe():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/recipes/generate"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json",
    }
    payload = {
        "ingredients": [
            {"name": "tomato", "quantity": 200, "unit": "g"},
            {"name": "onion", "quantity": 1, "unit": "adet"},
            {"name": "olive oil", "quantity": 2, "unit": "tbsp"}
        ],
        "language": "en",
        "servings": 4,
        "maxTimeMinutes": 60,
        "dietTags": ["vegetarian", "gluten-free"],
        "allergens": ["nuts"]
    }

    try:
        resp = requests.post(url, headers=headers, json=payload, timeout=30)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    assert resp.status_code == 200, f"Expected 200 OK, got {resp.status_code}"

    try:
        data = resp.json()
    except ValueError:
        assert False, "Response is not valid JSON"

    # Validate presence and types of required fields
    required_str_fields = ["id", "title", "description", "language", "difficulty", "cuisine", "disclaimer"]
    for field in required_str_fields:
        assert field in data, f"Missing required field '{field}'"
        assert isinstance(data[field], str), f"Field '{field}' should be a string"

    # Language echoes request
    assert data["language"] == payload["language"], f"Language mismatch: expected {payload['language']}"

    # Servings echoes request
    assert "servings" in data, "Missing 'servings'"
    assert isinstance(data["servings"], int), "'servings' should be an integer"
    assert data["servings"] == payload["servings"], f"Servings mismatch: expected {payload['servings']}"

    # Validate time fields
    for time_field in ["prepTimeMinutes", "cookTimeMinutes", "totalTimeMinutes"]:
        assert time_field in data, f"Missing '{time_field}'"
        assert isinstance(data[time_field], int), f"{time_field} should be int"

    # totalTimeMinutes must equal prepTimeMinutes + cookTimeMinutes
    assert data["totalTimeMinutes"] == data["prepTimeMinutes"] + data["cookTimeMinutes"], (
        f"totalTimeMinutes {data['totalTimeMinutes']} does not equal prepTimeMinutes {data['prepTimeMinutes']} + cookTimeMinutes {data['cookTimeMinutes']}"
    )

    # Validate usedIngredients echoes request ingredients
    assert "usedIngredients" in data, "Missing 'usedIngredients'"
    used = data["usedIngredients"]
    assert isinstance(used, list), "'usedIngredients' should be a list"
    assert len(used) == len(payload["ingredients"]), "Number of usedIngredients doesn't match request ingredients"
    # Check each used ingredient matches name and fields properly
    for req_ing, used_ing in zip(payload["ingredients"], used):
        assert isinstance(used_ing, dict), "Each usedIngredient should be an object"
        assert "name" in used_ing, "usedIngredient missing 'name'"
        assert used_ing["name"] == req_ing["name"], f"usedIngredient name {used_ing['name']} does not match request {req_ing['name']}"
        if "quantity" in req_ing:
            assert "quantity" in used_ing, "usedIngredient missing 'quantity'"
            assert used_ing["quantity"] == req_ing["quantity"], f"usedIngredient quantity mismatch for {used_ing['name']}"
        if "unit" in req_ing:
            assert "unit" in used_ing, "usedIngredient missing 'unit'"
            assert used_ing["unit"] == req_ing["unit"], f"usedIngredient unit mismatch for {used_ing['name']}"

    # missingIngredients should be list (can be empty)
    assert "missingIngredients" in data, "Missing 'missingIngredients'"
    assert isinstance(data["missingIngredients"], list), "'missingIngredients' should be a list"
    for missing in data["missingIngredients"]:
        assert isinstance(missing, dict), "missingIngredient should be object"
        for key in ["id", "name", "quantity", "unit"]:
            assert key in missing, f"missingIngredient missing '{key}'"

    # Steps is list of ordered steps starting at 1
    assert "steps" in data, "Missing 'steps'"
    steps = data["steps"]
    assert isinstance(steps, list), "'steps' should be a list"
    order_values = []
    for step in steps:
        assert isinstance(step, dict), "Each step should be object"
        assert "order" in step and "text" in step, "Step missing 'order' or 'text'"
        assert isinstance(step["order"], int), "'order' should be int"
        assert isinstance(step["text"], str), "'text' should be string"
        order_values.append(step["order"])
    assert order_values == sorted(order_values), "Steps are not in ascending order by 'order'"
    assert order_values[0] == 1, "Steps do not start with order 1"

    # dietTags echoes request or is empty list
    assert "dietTags" in data, "Missing 'dietTags'"
    assert isinstance(data["dietTags"], list), "'dietTags' should be a list"
    assert sorted(data["dietTags"]) == sorted(payload["dietTags"]), "dietTags do not echo request"

    # allergenWarnings contains one warning per requested allergen
    assert "allergenWarnings" in data, "Missing 'allergenWarnings'"
    allergen_warnings = data["allergenWarnings"]
    assert isinstance(allergen_warnings, list), "'allergenWarnings' should be a list"
    # There should be at least one warning per allergen requested (localized strings)
    assert len(allergen_warnings) >= len(payload["allergens"]), "Fewer allergen warnings than requested allergens"

    # safetyNotes is a list of strings (may be empty)
    assert "safetyNotes" in data, "Missing 'safetyNotes'"
    assert isinstance(data["safetyNotes"], list), "'safetyNotes' should be a list"
    for note in data["safetyNotes"]:
        assert isinstance(note, str), "Each safetyNote should be a string"

    # ai field validation
    assert "ai" in data, "Missing 'ai'"
    ai = data["ai"]
    assert isinstance(ai, dict), "'ai' should be an object"
    required_ai_fields = ["provider", "promptVersion", "schemaVersion", "generatedAt"]
    for f in required_ai_fields:
        assert f in ai, f"ai missing '{f}'"
    assert ai["provider"] == "mock", "ai.provider should be 'mock'"
    assert ai["schemaVersion"] == "recipe-v1", "ai.schemaVersion should be 'recipe-v1'"

test_post_api_v1_recipes_generate_valid_request_returns_localized_recipe()