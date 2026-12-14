package com.knowsphere.common;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns provider/library exceptions into short, secret-free text plus an actionable hint (admin diagnostics, logs). */
public final class ErrorHints {
    private ErrorHints() {}

    private static final Pattern KEY_TOKEN = Pattern.compile("(AIza|AQ\\.)[A-Za-z0-9_\\-.]{10,}");
    private static final Pattern KEY_PARAM = Pattern.compile("(?i)(key=|bearer\\s+)[^&\\s\"']+");

    public static String redact(String s) {
        if (s == null) return "";
        return KEY_PARAM.matcher(KEY_TOKEN.matcher(s).replaceAll("[redacted-key]")).replaceAll("$1[redacted]");
    }

    /** Collects the distinct messages along the cause chain, redacted and truncated. */
    public static String summarize(Throwable t) {
        Set<String> parts = new LinkedHashSet<>();
        Throwable cur = t;
        for (int i = 0; i < 6 && cur != null; i++, cur = cur.getCause()) {
            String m = cur.getMessage();
            parts.add(m == null || m.isBlank() ? cur.getClass().getSimpleName() : m.strip().replaceAll("\\s+", " "));
        }
        return TextAnalysis.truncate(redact(String.join(" | ", parts)), 400);
    }

    public static boolean isQuota(Throwable t) {
        String s = summarize(t).toLowerCase();
        return s.contains("429") || s.contains("resource_exhausted") || s.contains("quota");
    }

    /** Quota exhausted, or the model does not exist / is retired: another configured model may still work. */
    public static boolean isFallbackWorthy(Throwable t) {
        String s = summarize(t).toLowerCase();
        return isQuota(t) || s.contains("404") || s.contains("not_found") || s.contains("no longer available") || s.contains("not found");
    }

    /** A message safe to show to any user: says what kind of problem it is without exposing provider details. */
    public static String userMessage(Throwable t) {
        String s = summarize(t).toLowerCase();
        if (s.contains("429") || s.contains("quota") || s.contains("resource_exhausted") || s.contains("rate limit")) {
            return "The AI service has reached its usage limit. Please wait a minute and try again.";
        }
        if (s.contains("503") || s.contains("unavailable") || s.contains("overloaded") || s.contains("high demand")) {
            return "The AI service is busy right now. Please try again in a moment.";
        }
        if (s.contains("401") || s.contains("403") || s.contains("api key") || s.contains("permission_denied") || s.contains("unauthenticated")) {
            return "The AI service rejected this server's credentials. The administrator should open Admin > System check.";
        }
        if (s.contains("404") || s.contains("not found") || s.contains("no longer available")) {
            return "The configured AI model is not available. The administrator should open Admin > System check.";
        }
        if (s.contains("timed out") || s.contains("timeout") || s.contains("connection refused") || s.contains("i/o error")) {
            return "The AI service took too long to respond. Please try again.";
        }
        return "The AI service is temporarily unavailable. Please try again in a moment.";
    }

    public static String hint(String text) {
        String s = text == null ? "" : text.toLowerCase();
        if (s.contains("401") || s.contains("403") || s.contains("api key") || s.contains("api_key") || s.contains("unauthenticated")
                || s.contains("permission_denied") || s.contains("invalid authentication")) {
            return "The provider rejected the credentials. Check LLM_API_KEY: Google AI Studio keys start with 'AIza'; "
                    + "Vertex AI keys (starting 'AQ.') are not accepted by the AI Studio endpoint. You can also set LLM_BASE_URL.";
        }
        if (s.contains("404") || s.contains("not found") || s.contains("not supported") || s.contains("unknown model")) {
            return "The model was not found. Check LLM_MODEL / EMBEDDING_MODEL spelling and that your key may use that model.";
        }
        if (s.contains("429") || s.contains("quota") || s.contains("rate limit") || s.contains("resource_exhausted")) {
            return "Rate limit or quota reached. Wait a minute, or check your Gemini quota and billing.";
        }
        if (s.contains("timed out") || s.contains("timeout") || s.contains("unknownhost") || s.contains("connection refused")
                || s.contains("i/o error") || s.contains("resourceaccess")) {
            return "The provider could not be reached. Check the server's internet access, DNS and any proxy.";
        }
        return "See the backend log for details: docker compose logs backend --tail=100";
    }
}
