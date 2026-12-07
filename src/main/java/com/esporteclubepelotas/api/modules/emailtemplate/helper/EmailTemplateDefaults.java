package com.esporteclubepelotas.api.modules.emailtemplate.helper;

import com.esporteclubepelotas.api.modules.emailtemplate.entity.EmailTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EmailTemplateDefaults {

    public static final String KEY_EMAIL_VERIFICATION = "EMAIL_VERIFICATION";
    public static final String KEY_EMAIL_VERIFICATION_RESEND = "EMAIL_VERIFICATION_RESEND";
    public static final String KEY_RESET_PASSWORD = "RESET_PASSWORD";
    public static final String KEY_ADMIN_RESET_PASSWORD = "ADMIN_RESET_PASSWORD";
    public static final String KEY_CHANGE_CONTACT = "CHANGE_CONTACT";
    public static final String KEY_NEWSLETTER_WELCOME = "NEWSLETTER_WELCOME";
    public static final String KEY_NEWS_NEWSLETTER = "NEWS_NEWSLETTER";

    public record TemplateSpec(
            String key,
            String name,
            String description,
            String subject,
            String preheader,
            String headerSubtitle,
            String heading,
            String bodyHtml,
            String ctaLabel,
            String ctaUrlPlaceholder,
            String footerText,
            List<String> variables,
            Map<String, String> sampleVariables
    ) {}

    private static final String DEFAULT_FOOTER = "Esporte Clube Pelotas • Avenida Bento Gonçalves, 2714 • Pelotas/RS";

    private static final Map<String, TemplateSpec> SPECS = buildSpecs();

    private EmailTemplateDefaults() {}

    public static TemplateSpec getSpec(String templateKey) {
        return SPECS.get(templateKey);
    }

    public static List<TemplateSpec> allSpecs() {
        return List.copyOf(SPECS.values());
    }

    public static EmailTemplate toNewEntity(TemplateSpec spec) {
        return EmailTemplate.builder()
                .templateKey(spec.key())
                .name(spec.name())
                .description(spec.description())
                .subject(spec.subject())
                .preheader(spec.preheader())
                .headerBgColor("#0f2d59")
                .accentColor("#fbc02d")
                .headerTitle("Esporte Clube Pelotas")
                .headerSubtitle(spec.headerSubtitle())
                .heading(spec.heading())
                .bodyHtml(spec.bodyHtml())
                .ctaLabel(spec.ctaLabel())
                .ctaUrlPlaceholder(spec.ctaUrlPlaceholder())
                .footerText(spec.footerText())
                .availableVariables(toJsonArray(spec.variables()))
                .active(true)
                .build();
    }

    public static String toJsonArray(List<String> variables) {
        if (variables == null || variables.isEmpty()) {
            return "[]";
        }
        String joined = variables.stream()
                .map(v -> "\"" + v.replace("\"", "") + "\"")
                .reduce((a, b) -> a + "," + b)
                .orElse("");
        return "[" + joined + "]";
    }

    private static Map<String, TemplateSpec> buildSpecs() {
        Map<String, TemplateSpec> map = new LinkedHashMap<>();

        map.put(KEY_EMAIL_VERIFICATION, new TemplateSpec(
                KEY_EMAIL_VERIFICATION,
                "Verificação de E-mail (Cadastro)",
                "Enviado ao torcedor ou sócio logo após criar sua conta para validar o endereço de e-mail.",
                "Seu código de verificação - E.C. Pelotas",
                "Confirme seu cadastro no Portal Áureo-Cerúleo com seu código de 6 dígitos.",
                "Portal Áureo-Cerúleo",
                "Bem-vindo ao Lobo!",
                "<p>Falta pouco para finalizar o seu cadastro no Portal Oficial do <strong>Esporte Clube Pelotas</strong>.</p>"
                        + "<p>Use o código de segurança abaixo na tela de confirmação para ativar a sua conta:</p>"
                        + "<div style=\"background-color:#f1f5f9;border:1px solid #cbd5e1;border-radius:12px;padding:24px;text-align:center;margin:24px 0;\">"
                        + "<div style=\"font-size:32px;font-weight:800;letter-spacing:8px;color:#0f2d59;font-family:monospace;\">{{codigo}}</div></div>"
                        + "<p style=\"font-size:13px;color:#64748b;\">Este código é válido por <strong>{{validade_minutos}} minutos</strong>. Se você não realizou esta solicitação, pode ignorar este e-mail com segurança.</p>",
                null,
                null,
                DEFAULT_FOOTER,
                List.of("codigo", "validade_minutos"),
                Map.of("codigo", "190800", "validade_minutos", "60")
        ));

        map.put(KEY_EMAIL_VERIFICATION_RESEND, new TemplateSpec(
                KEY_EMAIL_VERIFICATION_RESEND,
                "Reenvio de Código de Verificação",
                "Disparado quando o usuário ou o painel administrativo solicita o reenvio do código de ativação.",
                "Novo código de verificação - E.C. Pelotas",
                "Aqui está o seu novo código de validação para acessar o portal.",
                "Validação de Conta",
                "Novo Código de Verificação",
                "<p>Conforme solicitado, geramos um novo código de verificação para validar o seu endereço de e-mail.</p>"
                        + "<p>Utilize o código abaixo na tela de confirmação:</p>"
                        + "<div style=\"background-color:#f1f5f9;border:1px solid #cbd5e1;border-radius:12px;padding:24px;text-align:center;margin:24px 0;\">"
                        + "<div style=\"font-size:32px;font-weight:800;letter-spacing:8px;color:#0f2d59;font-family:monospace;\">{{codigo}}</div></div>"
                        + "<p style=\"font-size:13px;color:#64748b;\">Este código expira em <strong>{{validade_minutos}} minutos</strong>. Códigos anteriores foram invalidados automaticamente.</p>",
                null,
                null,
                DEFAULT_FOOTER,
                List.of("codigo", "validade_minutos"),
                Map.of("codigo", "908190", "validade_minutos", "60")
        ));

        map.put(KEY_RESET_PASSWORD, new TemplateSpec(
                KEY_RESET_PASSWORD,
                "Redefinição de Senha",
                "Enviado quando o próprio usuário clica em \"Esqueci minha senha\" na tela de login.",
                "Redefinição de Senha - E.C. Pelotas",
                "Recebemos um pedido para alterar a senha da sua conta no Portal do Lobo.",
                "Segurança da Conta",
                "Recuperação de Acesso",
                "<p>Recebemos uma solicitação para redefinir a senha da sua conta vinculada ao portal oficial do <strong>Esporte Clube Pelotas</strong>.</p>"
                        + "<p>Clique no botão abaixo para cadastrar uma nova senha de acesso:</p>"
                        + "<p style=\"font-size:13px;color:#64748b;margin-top:20px;\">Por segurança, este link é válido por <strong>{{validade_minutos}} minutos</strong>. Caso não tenha feito esta solicitação, nenhuma ação é necessária.</p>",
                "Redefinir Minha Senha",
                "{{link_redefinicao}}",
                DEFAULT_FOOTER,
                List.of("link_redefinicao", "validade_minutos"),
                Map.of("link_redefinicao", "https://ecpelotas.com.br/reset-password?token=exemplo-1908", "validade_minutos", "60")
        ));

        map.put(KEY_ADMIN_RESET_PASSWORD, new TemplateSpec(
                KEY_ADMIN_RESET_PASSWORD,
                "Redefinição de Senha pelo Administrador",
                "Disparado quando a gestão ou diretoria envia um link de redefinição de senha para um usuário.",
                "Redefinição de Senha Solicitada pelo Administrador - E.C. Pelotas",
                "A equipe do Portal Áureo-Cerúleo enviou um link para você definir uma nova senha.",
                "Suporte Administrativo",
                "Redefinição de Senha Solicitada",
                "<p>Um administrador do portal do <strong>Esporte Clube Pelotas</strong> solicitou o envio de um link seguro para você atualizar a sua senha.</p>"
                        + "<p>Clique no botão abaixo para escolher sua nova senha:</p>"
                        + "<p style=\"font-size:13px;color:#64748b;margin-top:20px;\">Este link expira automaticamente em <strong>{{validade_minutos}} minutos</strong>.</p>",
                "Criar Nova Senha",
                "{{link_redefinicao}}",
                DEFAULT_FOOTER,
                List.of("link_redefinicao", "validade_minutos"),
                Map.of("link_redefinicao", "https://ecpelotas.com.br/reset-password?token=admin-1908", "validade_minutos", "60")
        ));

        map.put(KEY_CHANGE_CONTACT, new TemplateSpec(
                KEY_CHANGE_CONTACT,
                "Confirmação de Troca de E-mail ou Celular",
                "Enviado com código de segurança sempre que o usuário altera seu e-mail ou telefone no perfil.",
                "Confirmação de Alteração - E.C. Pelotas",
                "Confirme a alteração de contato na sua conta com este código.",
                "Proteção de Dados",
                "Confirme sua Alteração de Dados",
                "<p>Você solicitou a alteração do seu <strong>{{tipo}}</strong> para <strong>{{novo_valor}}</strong> no portal do Esporte Clube Pelotas.</p>"
                        + "<p>Insira o código de confirmação abaixo na aba de segurança do seu perfil:</p>"
                        + "<div style=\"background-color:#f1f5f9;border:1px solid #cbd5e1;border-radius:12px;padding:24px;text-align:center;margin:24px 0;\">"
                        + "<div style=\"font-size:32px;font-weight:800;letter-spacing:8px;color:#0f2d59;font-family:monospace;\">{{codigo}}</div></div>"
                        + "<p style=\"font-size:13px;color:#64748b;\">Este código expira em <strong>{{validade_horas}} horas</strong>.</p>",
                null,
                null,
                DEFAULT_FOOTER,
                List.of("tipo", "novo_valor", "codigo", "validade_horas"),
                Map.of("tipo", "e-mail", "novo_valor", "socio@ecpelotas.com.br", "codigo", "481908", "validade_horas", "2")
        ));

        map.put(KEY_NEWSLETTER_WELCOME, new TemplateSpec(
                KEY_NEWSLETTER_WELCOME,
                "Boas-vindas à Newsletter Oficial",
                "Enviado imediatamente ao assinante após inscrição na Newsletter Áureo-Cerúlea.",
                "Bem-vindo à Newsletter Oficial - E.C. Pelotas",
                "Você agora faz parte da lista oficial de notícias do Esporte Clube Pelotas!",
                "Newsletter Oficial",
                "Olá, {{nome}}! Você está na Alcateia!",
                "<p>Sua inscrição na <strong>Newsletter Oficial do Esporte Clube Pelotas</strong> foi confirmada com sucesso!</p>"
                        + "<p>A partir de agora você receberá notícias em primeira mão, comunicados oficiais, bastidores e novidades da Boca do Lobo diretamente no seu e-mail.</p>",
                "Acessar o Portal do Lobo",
                "{{link_portal}}",
                "Esporte Clube Pelotas • Você recebeu este e-mail por se inscrever na Newsletter Oficial.",
                List.of("nome", "link_portal", "link_descadastro"),
                Map.of(
                        "nome", "Torcedor Áureo-Cerúleo",
                        "link_portal", "https://ecpelotas.com.br",
                        "link_descadastro", "https://ecpelotas.com.br/newsletter/cancelar?token=exemplo"
                )
        ));

        map.put(KEY_NEWS_NEWSLETTER, new TemplateSpec(
                KEY_NEWS_NEWSLETTER,
                "Disparo de Nova Matéria (Newsletter)",
                "Enviado para todos os inscritos ativos sempre que uma nova notícia é publicada com envio de newsletter.",
                "📰 E.C. Pelotas: {{titulo}}",
                "{{resumo}}",
                "Notícias da Boca do Lobo",
                "{{titulo}}",
                "<div style=\"display:inline-block;background-color:#0f2d59;color:#fbc02d;font-size:11px;font-weight:800;padding:4px 10px;border-radius:6px;text-transform:uppercase;letter-spacing:0.06em;margin-bottom:14px;\">{{categoria}}</div>"
                        + "<p style=\"font-size:15px;color:#475569;font-weight:600;margin-top:0;\">{{subtitulo}}</p>"
                        + "<p>{{resumo}}</p>",
                "Ler Matéria Completa",
                "{{link_materia}}",
                "Esporte Clube Pelotas • Newsletter Oficial do Torcedor Áureo-Cerúleo.",
                List.of("titulo", "subtitulo", "resumo", "categoria", "imagem_capa", "link_materia", "link_descadastro"),
                Map.of(
                        "titulo", "Lobo vence clássico na Boca do Lobo diante de grande público",
                        "subtitulo", "Com atuação dominante, Pelotas garante os três pontos na Avenida Bento Gonçalves.",
                        "resumo", "Diante da torcida áureo-cerúlea, o Esporte Clube Pelotas impôs ritmo forte desde o apito inicial e comemorou mais uma vitória em casa.",
                        "categoria", "Futebol Profissional",
                        "imagem_capa", "",
                        "link_materia", "https://ecpelotas.com.br/noticias/lobo-vence-classico",
                        "link_descadastro", "https://ecpelotas.com.br/newsletter/cancelar?token=exemplo"
                )
        ));

        return Map.copyOf(map);
    }
}
