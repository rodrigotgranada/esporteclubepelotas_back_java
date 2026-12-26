package com.esporteclubepelotas.api.modules.emailtemplate.helper;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.emailtemplate.entity.EmailTemplate;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.HtmlUtils;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class EmailTemplateRenderer {

    private static final Pattern HEX_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([a-zA-Z0-9_]+)}}");

    private static final Safelist EMAIL_BODY_SAFELIST = Safelist.relaxed()
            .addTags("div", "span", "hr", "table", "thead", "tbody", "tr", "td", "th", "h1", "h2", "h3", "h4", "p", "br", "strong", "em", "ul", "ol", "li", "a", "img")
            .addAttributes(":all", "style", "class", "align", "width", "height")
            .addAttributes("a", "href", "target", "rel")
            .addAttributes("img", "src", "alt")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https")
            .preserveRelativeLinks(false);

    public record RenderedEmail(String subject, String html) {}

    private EmailTemplateRenderer() {}

    public static String validateNonRedHex(String hex, String fieldLabel) {
        if (hex == null || !HEX_PATTERN.matcher(hex.trim()).matches()) {
            throw new BusinessException(fieldLabel + " deve estar no formato hexadecimal #RRGGBB.", HttpStatus.BAD_REQUEST);
        }
        String normalized = hex.trim().toLowerCase();
        int r = Integer.parseInt(normalized.substring(1, 3), 16);
        int g = Integer.parseInt(normalized.substring(3, 5), 16);
        int b = Integer.parseInt(normalized.substring(5, 7), 16);

        // Rivalidade histórica: bloqueia tons de vermelho puro/dominante, permitindo laranja alerta (#ea580c).
        if (r >= 150 && g <= 90 && b <= 90) {
            throw new BusinessException(
                    "A cor vermelha é estritamente proibida no Portal do Esporte Clube Pelotas. Utilize azul, dourado, ardósia ou laranja alerta (#ea580c).",
                    HttpStatus.BAD_REQUEST
            );
        }
        return normalized;
    }

    public static String sanitizeBodyHtml(String rawHtml) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return "<p></p>";
        }
        Document.OutputSettings outputSettings = new Document.OutputSettings().prettyPrint(false);
        return Jsoup.clean(rawHtml, "", EMAIL_BODY_SAFELIST, outputSettings);
    }

    public static RenderedEmail render(
            EmailTemplate template,
            Map<String, String> variables,
            String unsubscribeUrl
    ) {
        Map<String, String> vars = variables != null ? variables : Map.of();

        String renderedSubject = interpolatePlain(template.getSubject(), vars);
        String headerBg = safeColor(template.getHeaderBgColor(), "#0f2d59");
        String accent = safeColor(template.getAccentColor(), "#fbc02d");
        String ctaTextColor = computeContrastText(accent);

        String preheader = interpolatePlain(template.getPreheader(), vars);
        String headerTitle = interpolatePlain(template.getHeaderTitle(), vars);
        String headerSubtitle = interpolatePlain(template.getHeaderSubtitle(), vars);
        String heading = interpolatePlain(template.getHeading(), vars);
        String safeBody = interpolateHtml(sanitizeBodyHtml(template.getBodyHtml()), vars);

        String logoBlock = buildImageBlock(template.getLogoUrl(), headerTitle, "max-height:56px;width:auto;margin:0 auto 12px auto;display:block;");
        String bannerSource = firstHttpUrl(vars.get("imagem_capa"), template.getBannerUrl());
        String bannerBlock = buildImageBlock(bannerSource, heading, "width:100%;max-height:260px;object-fit:cover;display:block;");

        String ctaBlock = buildCtaBlock(template.getCtaLabel(), template.getCtaUrlPlaceholder(), vars, accent, ctaTextColor);
        String footerText = interpolatePlain(template.getFooterText(), vars);
        String unsubscribeBlock = buildUnsubscribeBlock(unsubscribeUrl);

        String subtitleHtml = !headerSubtitle.isBlank()
                ? "<div style=\"color:" + accent + ";font-size:12px;font-weight:700;letter-spacing:0.1em;text-transform:uppercase;margin-top:6px;\">"
                        + HtmlUtils.htmlEscape(headerSubtitle) + "</div>"
                : "";

        String preheaderHtml = !preheader.isBlank()
                ? "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;font-size:1px;line-height:1px;\">"
                        + HtmlUtils.htmlEscape(preheader) + "</div>"
                : "";

        String html = """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f8fafc;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#1e293b;">
                  %s
                  <div style="max-width:600px;margin:32px auto;background-color:#ffffff;border-radius:12px;overflow:hidden;border:1px solid #e2e8f0;box-shadow:0 4px 16px rgba(15,45,89,0.06);">
                    <div style="background-color:%s;padding:28px 24px;text-align:center;border-bottom:4px solid %s;">
                      %s
                      <h1 style="margin:0;color:#ffffff;font-size:20px;font-weight:800;letter-spacing:0.04em;text-transform:uppercase;">%s</h1>
                      %s
                    </div>
                    %s
                    <div style="padding:32px 28px;line-height:1.6;font-size:15px;color:#1e293b;">
                      <h2 style="color:%s;margin-top:0;margin-bottom:16px;font-size:20px;line-height:1.3;">%s</h2>
                      <div>%s</div>
                      %s
                    </div>
                    <div style="background-color:#f1f5f9;padding:22px 24px;text-align:center;font-size:12px;color:#64748b;border-top:1px solid #e2e8f0;">
                      <p style="margin:0;"><strong>%s</strong></p>
                      %s
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(renderedSubject),
                preheaderHtml,
                headerBg,
                accent,
                logoBlock,
                HtmlUtils.htmlEscape(headerTitle),
                subtitleHtml,
                bannerBlock,
                headerBg,
                HtmlUtils.htmlEscape(heading),
                safeBody,
                ctaBlock,
                HtmlUtils.htmlEscape(footerText.isBlank() ? "Esporte Clube Pelotas" : footerText),
                unsubscribeBlock
        );

        return new RenderedEmail(renderedSubject, html);
    }

    private static String interpolatePlain(String template, Map<String, String> vars) {
        if (template == null) return "";
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String val = vars.getOrDefault(key, "");
            matcher.appendReplacement(sb, Matcher.quoteReplacement(val != null ? val : ""));
        }
        matcher.appendTail(sb);
        return sb.toString().trim();
    }

    private static String interpolateHtml(String sanitizedHtml, Map<String, String> vars) {
        if (sanitizedHtml == null) return "";
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(sanitizedHtml);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String raw = vars.getOrDefault(key, "");
            String escaped = raw != null ? HtmlUtils.htmlEscape(raw) : "";
            matcher.appendReplacement(sb, Matcher.quoteReplacement(escaped));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String buildImageBlock(String rawUrl, String alt, String style) {
        String safeUrl = sanitizeHttpUrl(rawUrl);
        if (safeUrl.isBlank()) {
            return "";
        }
        return "<img src=\"" + safeUrl + "\" alt=\"" + HtmlUtils.htmlEscape(alt) + "\" style=\"" + style + "\" />";
    }

    private static String buildCtaBlock(
            String rawLabel,
            String rawUrlPlaceholder,
            Map<String, String> vars,
            String buttonBg,
            String buttonText
    ) {
        String label = interpolatePlain(rawLabel, vars);
        String resolvedUrl = sanitizeHttpUrl(interpolatePlain(rawUrlPlaceholder, vars));
        if (label.isBlank() || resolvedUrl.isBlank()) {
            return "";
        }
        return "<div style=\"text-align:center;margin:28px 0 8px 0;\">"
                + "<a href=\"" + resolvedUrl + "\" style=\"display:inline-block;background-color:" + buttonBg
                + ";color:" + buttonText + ";padding:14px 28px;border-radius:8px;text-decoration:none;font-weight:800;font-size:15px;\">"
                + HtmlUtils.htmlEscape(label) + "</a></div>";
    }

    private static String buildUnsubscribeBlock(String unsubscribeUrl) {
        String safeUnsub = sanitizeHttpUrl(unsubscribeUrl);
        if (safeUnsub.isBlank()) {
            return "";
        }
        return "<p style=\"margin:10px 0 0 0;\">Não deseja mais receber nossa newsletter? "
                + "<a href=\"" + safeUnsub + "\" style=\"color:#0f2d59;text-decoration:underline;font-weight:600;\">Cancelar inscrição</a>.</p>";
    }

    private static String firstHttpUrl(String primary, String fallback) {
        String safePrimary = sanitizeHttpUrl(primary);
        if (!safePrimary.isBlank()) {
            return safePrimary;
        }
        return sanitizeHttpUrl(fallback);
    }

    private static String sanitizeHttpUrl(String rawUrl) {
        if (rawUrl == null) return "";
        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            return HtmlUtils.htmlEscape(trimmed);
        }
        return "";
    }

    private static String safeColor(String hex, String fallback) {
        if (hex != null && HEX_PATTERN.matcher(hex.trim()).matches()) {
            return hex.trim().toLowerCase();
        }
        return fallback;
    }

    private static String computeContrastText(String hexColor) {
        int r = Integer.parseInt(hexColor.substring(1, 3), 16);
        int g = Integer.parseInt(hexColor.substring(3, 5), 16);
        int b = Integer.parseInt(hexColor.substring(5, 7), 16);
        double luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return luminance > 0.62 ? "#0f2d59" : "#ffffff";
    }
}
