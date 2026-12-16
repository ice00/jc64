package sw_emulator.software.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;

/**
 * Utility to validate AI backend configurations (URL, model, API key)
 * by sending a lightweight test prompt and capturing error details.
 * 
 * Requires Java 11+ for java.net.http.HttpClient.
 * Comments are in English as requested.
 */
public class AITestClient {

    /**
     * Sends a test request to the AI endpoint and returns the result.
     *
     * @param endpoint the full /v1/chat/completions URL
     * @param model    the model identifier string
     * @param apiKey   the API key (can be null/empty for local backends)
     * @return a Map containing 'success' (Boolean), 'message' (String) and 'detail' (String, optional)
     */
    /**
     * Sends a test request to the AI endpoint and returns the result.
     *
     * @param config the AIBackendConfig containing endpoint, model, and auth details
     * @return a Map containing 'success' (Boolean), 'message' (String) and 'detail' (String, optional)
     */
    public static Map<String, Object> validateConfiguration(AIBackendConfig config) {
        Map<String, Object> result = new HashMap<>();
        
        String endpoint   = config.getEndpoint();
        String model      = config.getModel();
        String apiKey     = config.getApiKey();
        String authName   = config.getAuthHeaderName();
        String authPrefix = config.getAuthHeaderPrefix();

        // Escape special characters to prevent malformed JSON payloads
        String safeModel = escapeJson(model);
        String safeApiKey = escapeJson(apiKey);

        String jsonPayload = "{\n" +
            "  \"model\": \"" + safeModel + "\",\n" +
            "  \"messages\": [{\"role\": \"user\", \"content\": \"Say OK\"}],\n" +
            "  \"max_tokens\": 5\n" +
            "}";

        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(10))
                    .build();

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload));

            if (apiKey != null && !apiKey.isBlank() && authName != null) {
                String authValue = (authPrefix != null && !authPrefix.isEmpty()) 
                    ? authPrefix + " " + safeApiKey 
                    : safeApiKey;
                requestBuilder.header(authName, authValue);
            }

            HttpResponse<String> response = client.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
            int statusCode = response.statusCode();
            String body = response.body();

            if (statusCode == 200) {
                result.put("success", true);
                result.put("message", "✅ Configuration valid. Model responded successfully.");
                result.put("detail", body);
            } else {
                // Extract meaningful error message from standard OpenAI-compatible error JSON
                String apiError = extractApiErrorMessage(body);
                result.put("success", false);
                result.put("message", "❌ API Error " + statusCode + ": " + apiError);
            }

        } catch (java.io.IOException e) {
            result.put("success", false);
            result.put("message", "🌐 Network/Connection Error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.put("success", false);
            result.put("message", "⏹️ Request interrupted: " + e.getMessage());
        }
        
        return result;
    }

    /**
     * Attempts to parse the error message from a JSON API response.
     * Handles both { "error": "msg" } and { "error": { "message": "msg" } } structures.
     */
    private static String extractApiErrorMessage(String jsonBody) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return "Empty response body.";
        }
        try {
            if (jsonBody.contains("\"error\"")) {
                int errIdx = jsonBody.toLowerCase().indexOf("\"error\"") + 7;
                int colonIdx = jsonBody.indexOf(':', errIdx);
                String val = jsonBody.substring(colonIdx + 1).trim();
                
                // Remove surrounding quotes, commas, and whitespace
                val = val.replaceAll("^[\",\\s]+|[,\"\\s]+$", "");
                
                // If the error value is an object, look for the "message" field
                if (val.startsWith("{")) {
                    int msgIdx = val.toLowerCase().indexOf("\"message\"") + 9;
                    int msgColonIdx = val.indexOf(':', msgIdx);
                    if (msgColonIdx != -1) {
                        val = val.substring(msgColonIdx + 1).trim().replaceAll("^[\",\\s]+|[,\"\\s]+$", "");
                    }
                }
                return val;
            }
        } catch (Exception ignored) {
            // Fallback to raw string if parsing fails
        }
        return jsonBody.length() > 150 ? jsonBody.substring(0, 150) + "..." : jsonBody;
    }

    /**
     * Basic JSON string escaping helper.
     */
    private static String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }
}