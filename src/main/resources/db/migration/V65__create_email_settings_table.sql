CREATE TABLE IF NOT EXISTS public.email_settings (
    id VARCHAR(36) PRIMARY KEY,
    is_configured BOOLEAN NOT NULL DEFAULT FALSE,
    provider VARCHAR(20) NOT NULL DEFAULT 'RESEND',
    from_name VARCHAR(150) NOT NULL DEFAULT 'Esporte Clube Pelotas',
    from_email VARCHAR(200) NOT NULL DEFAULT 'atendimento@esporteclubepelotas.com.br',
    reply_to_email VARCHAR(200),
    resend_api_key_encrypted TEXT,
    smtp_preset VARCHAR(30) NOT NULL DEFAULT 'MICROSOFT_365',
    smtp_host VARCHAR(200),
    smtp_port INTEGER NOT NULL DEFAULT 587,
    smtp_security VARCHAR(20) NOT NULL DEFAULT 'STARTTLS',
    smtp_username VARCHAR(200),
    smtp_password_encrypted TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

INSERT INTO public.email_settings (
    id,
    is_configured,
    provider,
    from_name,
    from_email,
    smtp_preset,
    smtp_host,
    smtp_port,
    smtp_security
) VALUES (
    'default',
    FALSE,
    'RESEND',
    'Esporte Clube Pelotas',
    'atendimento@esporteclubepelotas.com.br',
    'MICROSOFT_365',
    'smtp.office365.com',
    587,
    'STARTTLS'
) ON CONFLICT (id) DO NOTHING;
