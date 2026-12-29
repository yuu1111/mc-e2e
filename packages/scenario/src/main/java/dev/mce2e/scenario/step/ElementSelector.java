package dev.mce2e.scenario.step;

import com.google.gson.JsonObject;

public record ElementSelector(String path, String label, String labelKey) {
    public ElementSelector {
        int specified = (path == null ? 0 : 1) + (label == null ? 0 : 1) + (labelKey == null ? 0 : 1);
        if (specified != 1) {
            throw new IllegalArgumentException("Exactly one of path, label, or labelKey is required");
        }
        if (path != null && path.isBlank()) {
            throw new IllegalArgumentException("path must not be blank");
        }
        if (label != null && label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        if (labelKey != null && labelKey.isBlank()) {
            throw new IllegalArgumentException("labelKey must not be blank");
        }
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        if (path != null) {
            object.addProperty("path", path);
        } else if (label != null) {
            object.addProperty("label", label);
        } else {
            object.addProperty("labelKey", labelKey);
        }
        return object;
    }

    public String describe() {
        if (path != null) {
            return "path=" + path;
        }
        if (label != null) {
            return "label=" + label;
        }
        return "labelKey=" + labelKey;
    }
}
