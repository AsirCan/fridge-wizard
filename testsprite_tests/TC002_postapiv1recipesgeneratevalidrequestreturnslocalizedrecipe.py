import requests

def test_post_api_v1_recipes_generate_valid_request_returns_localized_recipe():
    base_url = "http://localhost:8090"
    endpoint = "/api/v1/recipes/generate"
    url = base_url + endpoint
    headers = {
        "Content-Type": "application/json",
        "X-API-Key": "dev-mock-key"
    }
    payload = {
        "ingredients": [
            {"name": "tomato", "quantity": 200, "unit": "g"},
            {"name": "onion", "quantity": 1, "unit": "piece"},
            {"name": "olive oil", "quantity": 2, "unit": "tbsp"}
        ],
        "language": "en",
        "servings": 4,
        "maxTimeMinutes": 60,
        "dietTags": ["vegetarian", "gluten-free"],
        "allergens": ["nuts", "dairy"]
    }
    try:
        resp = requests.post(url, headers=headers, json=payload, timeout=30)
        assert resp.status_code == 200, f"Expected status 200, got {resp.status_code}"
        data = resp.json()
        # Validate required fields presence
        required_fields = ["id", "title", "description", "language", "servings", "prepTimeMinutes", "cookTimeMinutes",
                           "totalTimeMinutes", "usedIngredients", "missingIngredients", "steps", "difficulty", "cuisine",
                           "dietTags", "allergenWarnings", "safetyNotes", "disclaimer", "ai"]
        for field in required_fields:
            assert field in data, f"Missing field '{field}' in response"

        # Validate language echo
        assert data["language"] == payload["language"], "Language in response does not match request"

        # Validate servings echo
        assert data["servings"] == payload["servings"], "Servings in response does not match request"

        # Validate totalTimeMinutes equals prepTimeMinutes + cookTimeMinutes
        assert isinstance(data["prepTimeMinutes"], int) and isinstance(data["cookTimeMinutes"], int), \
            "prepTimeMinutes and cookTimeMinutes must be integers"
        total = data["prepTimeMinutes"] + data["cookTimeMinutes"]
        assert data["totalTimeMinutes"] == total, f"totalTimeMinutes {data['totalTimeMinutes']} != prep + cook {total}"

        # Validate usedIngredients mirror request ingredients (name and units canonical)
        used_ing = data["usedIngredients"]
        assert isinstance(used_ing, list), "usedIngredients must be a list"
        assert len(used_ing) == len(payload["ingredients"]), "usedIngredients length mismatch"
        # usedIngredients units must be canonical units (g, kg, ml, l, piece, tbsp, tsp, cup, clove, slice, bunch)
        valid_units = {"g", "kg", "ml", "l", "piece", "tbsp", "tsp", "cup", "clove", "slice", "bunch"}
        for original, used in zip(payload["ingredients"], used_ing):
            assert "name" in used and used["name"] == original["name"], f"Ingredient name mismatch: {used.get('name')} != {original['name']}"
            if "quantity" in original:
                assert "quantity" in used and used["quantity"] == original["quantity"], f"Ingredient quantity mismatch for {used.get('name')}"
            if "unit" in original:
                assert "unit" in used, f"Missing unit for ingredient {used.get('name')}"
                # The returned unit should be canonical and in valid_units
                assert used["unit"] in valid_units, f"Ingredient unit {used['unit']} not canonical for ingredient {used.get('name')}"

        # Validate steps ordering and structure
        steps = data["steps"]
        assert isinstance(steps, list) and len(steps) > 0, "Steps must be a non-empty list"
        expected_order = 1
        for step in steps:
            assert "order" in step and "text" in step, "Each step must have 'order' and 'text'"
            assert isinstance(step["order"], int), "'order' must be int"
            assert step["order"] == expected_order, f"Steps order should start at 1 and increment by 1, found {step['order']}"
            assert isinstance(step["text"], str) and len(step["text"]) > 0, "Step text must be a non-empty string"
            expected_order += 1

        # Validate dietTags echo
        assert "dietTags" in data and isinstance(data["dietTags"], list)
        assert data["dietTags"] == payload["dietTags"], "dietTags in response do not match request"

        # Validate allergenWarnings is a list with length equal to requested allergens
        allergen_warnings = data.get("allergenWarnings", [])
        assert isinstance(allergen_warnings, list), "allergenWarnings must be a list"
        # Each allergen requested should produce one warning (localized)
        assert len(allergen_warnings) == len(payload["allergens"]), \
            f"Expected {len(payload['allergens'])} allergenWarnings, got {len(allergen_warnings)}"

        # Validate safetyNotes is a list of strings
        safety_notes = data.get("safetyNotes", [])
        assert isinstance(safety_notes, list)
        for note in safety_notes:
            assert isinstance(note, str)

        # Validate disclaimer is a non-empty string
        disclaimer = data.get("disclaimer", "")
        assert isinstance(disclaimer, str) and len(disclaimer) > 0

        # Validate ai field contents
        ai = data.get("ai", {})
        assert isinstance(ai, dict), "ai must be an object"
        assert ai.get("provider") == "mock", "ai.provider must be 'mock'"
        assert "promptVersion" in ai, "ai.promptVersion missing"
        assert ai.get("schemaVersion") == "recipe-v1", "ai.schemaVersion must be 'recipe-v1'"
        assert "generatedAt" in ai, "ai.generatedAt missing"

        # Validate title contains first ingredient name (case insensitive)
        first_ing = payload["ingredients"][0]["name"].lower()
        assert first_ing in data["title"].lower(), f"title does not contain first ingredient name '{first_ing}'"

    except requests.RequestException as e:
        assert False, f"Request failed: {e}"
    except ValueError as e:
        assert False, f"Failed to parse JSON response: {e}"

test_post_api_v1_recipes_generate_valid_request_returns_localized_recipe()