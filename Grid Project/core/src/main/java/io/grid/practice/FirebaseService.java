package io.grid.practice;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

// BLOOD SWEAT AND TEARS BTW.
public class FirebaseService {
    public interface Callback {
        void complete(boolean success, String message);
    }

    private volatile String idToken;
    private volatile String userId;

    public boolean isSignedIn() { return idToken != null && userId != null; }

    public boolean isConfigured() {
        return FirebaseConfig.API_KEY != null && FirebaseConfig.API_KEY.startsWith("AIza")
            && !FirebaseConfig.API_KEY.contains("PASTE_")
            && FirebaseConfig.PROJECT_ID != null && !FirebaseConfig.PROJECT_ID.trim().isEmpty()
            && !FirebaseConfig.PROJECT_ID.contains("PASTE_");
    }

    public void signIn(final String email, final String password, final Callback callback) {
        requestAuth(email, password, false, callback);
    }

    public void createAccount(final String email, final String password, final Callback callback) {
        requestAuth(email, password, true, callback);
    }

    private void requestAuth(final String email, final String password, final boolean create, final Callback callback) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (!isConfigured()) throw new Exception("Firebase is not configured. Check the Web API key and Project ID in FirebaseConfig.java.");
                    if (email == null || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
                        throw new Exception("Enter a valid email address (example: name@example.com).");
                    if (password == null || password.length() < 6)
                        throw new Exception("Firebase passwords must be at least 6 characters long.");
                    String endpoint = create ? "signUp" : "signInWithPassword";
                    String body = "{\"email\":\"" + escape(email) + "\",\"password\":\"" + escape(password)
                        + "\",\"returnSecureToken\":true}";
                    String response = http("https://identitytoolkit.googleapis.com/v1/accounts:" + endpoint
                        + "?key=" + URLEncoder.encode(FirebaseConfig.API_KEY, "UTF-8"), "POST", body, null);
                    idToken = jsonValue(response, "idToken");
                    userId = jsonValue(response, "localId");
                    callback.complete(true, "Signed in as " + email);
                } catch (Exception e) {
                    callback.complete(false, friendlyAuthError(e.getMessage(), create));
                }
            }
        }).start();
    }

    private static String friendlyAuthError(String error, boolean creating) {
        if (error == null) return "Firebase could not complete the request. Check your connection and try again.";
        if (error.contains("EMAIL_EXISTS")) return "That email already has an account. Choose Sign In instead.";
        if (error.contains("WEAK_PASSWORD")) return "Password is too weak. Use at least 6 characters.";
        if (error.contains("INVALID_EMAIL")) return "That email address is not valid. Check the spelling.";
        if (error.contains("OPERATION_NOT_ALLOWED")) return "Email/Password sign-in is disabled. In Firebase, open Authentication > Sign-in method and enable Email/Password.";
        if (error.contains("API_KEY_INVALID") || error.contains("INVALID_API_KEY")) return "Firebase rejected the API key. Check the Web API key in Firebase project settings.";
        if (error.contains("PROJECT_NOT_FOUND") || error.contains("CONFIGURATION_NOT_FOUND")) return "Firebase project configuration was not found. Check the Project ID and Authentication setup.";
        if (error.contains("TOO_MANY_ATTEMPTS_TRY_LATER")) return "Firebase temporarily blocked requests. Wait a little and try again.";
        if (error.contains("EMAIL_NOT_FOUND") || error.contains("INVALID_LOGIN_CREDENTIALS") || error.contains("INVALID_PASSWORD")) return "Email or password is incorrect. If this is your first time, switch to Create Account with F1.";
        if (error.contains("NETWORK") || error.contains("UnknownHostException") || error.contains("timed out")) return "Could not reach Firebase. Check your internet connection and try again.";
        if (error.startsWith("HTTP ")) {
            int marker = error.indexOf("\"message\":\"");
            if (marker >= 0) {
                int from = marker + 11;
                int to = error.indexOf('"', from);
                if (to > from) return "Firebase error: " + error.substring(from, to).replace('_', ' ');
            }
        }
        return "Firebase " + (creating ? "account creation" : "sign-in") + " failed: " + error;
    }

    public void saveScore(final String username, final int score, final Callback callback) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (idToken == null) throw new Exception("Sign in before saving a score.");
                    String fields = "{\"fields\":{\"username\":{\"stringValue\":\"" + escape(username)
                        + "\"},\"score\":{\"integerValue\":\"" + score + "\"},\"uid\":{\"stringValue\":\""
                        + escape(userId) + "\"}}}";
                    String url = "https://firestore.googleapis.com/v1/projects/" + FirebaseConfig.PROJECT_ID
                        + "/databases/(default)/documents/scores";
                    http(url, "POST", fields, idToken);
                    callback.complete(true, "Score uploaded.");
                } catch (Exception e) {
                    callback.complete(false, "Cloud score not saved: " + e.getMessage());
                }
            }
        }).start();
    }


    public void getTopThree(final Callback callback) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (idToken == null) throw new Exception("Sign in to view the cloud leaderboard.");
                    String query = "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"scores\"}],"
                        + "\"orderBy\":[{\"field\":{\"fieldPath\":\"score\"},\"direction\":\"DESCENDING\"}],"
                        + "\"limit\":3}}";
                    String url = "https://firestore.googleapis.com/v1/projects/" + FirebaseConfig.PROJECT_ID
                        + "/databases/(default)/documents:runQuery";
                    String result = http(url, "POST", query, idToken);
                    callback.complete(true, formatTopThree(result));
                } catch (Exception e) {
                    callback.complete(false, "Leaderboard unavailable: " + e.getMessage());
                }
            }
        }).start();
    }

    private static String formatTopThree(String json) {
        StringBuilder b = new StringBuilder("TOP 3 CLOUD SCORES\n");
        java.util.regex.Matcher docs = java.util.regex.Pattern.compile("\\\"document\\\"\\s*:\\s*\\{(.*?)(?=\\},?\\s*\\{?\\s*\\\"document\\\"|$)", java.util.regex.Pattern.DOTALL).matcher(json);
        int rank = 1;
        while (docs.find() && rank <= 3) {
            String doc = docs.group(1);
            String username = jsonField(doc, "username", "stringValue");
            String score = jsonField(doc, "score", "integerValue");
            if (username != null && score != null) {
                b.append(rank++).append(". ").append(username).append(" — ").append(score).append("\n");
            }
        }
        if (rank == 1) b.append("No scores posted yet.");
        return b.toString();
    }

    private static String jsonField(String json, String field, String valueType) {
        String pattern = "\"" + field + "\"\\s*:\\s*\\{\\s*\"" + valueType
            + "\"\\s*:\\s*\"([^\"]*)\"";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String http(String address, String method, String body, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Content-Type", "application/json");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        c.setDoOutput(true);
        OutputStream os = c.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.close();
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        in.close();
        String result = new String(out.toByteArray(), "UTF-8");
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + result);
        return result;
    }

    private static String jsonValue(String json, String key) throws Exception {
        String pattern = "\"" + java.util.regex.Pattern.quote(key)
            + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.DOTALL).matcher(json);
        if (!matcher.find()) {
            java.util.regex.Matcher kindMatcher = java.util.regex.Pattern
                .compile("\"kind\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            String kind = kindMatcher.find() ? kindMatcher.group(1) : null;
            throw new Exception("Firebase returned an unexpected authentication response (missing "
                + key + (kind == null ? ")." : "; response type " + kind + ")."));
        }
        return matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
