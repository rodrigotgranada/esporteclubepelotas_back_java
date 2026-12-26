-- Migration V63: Simplifica as configurações da Loja Oficial no Portal
-- A loja oficial passa a ser um e-commerce externo contratado, mantendo apenas toggle e URL de redirecionamento.

ALTER TABLE public.settings
    DROP COLUMN IF EXISTS store_name,
    DROP COLUMN IF EXISTS store_description,
    DROP COLUMN IF EXISTS store_facade_url,
    DROP COLUMN IF EXISTS store_instagram_url,
    DROP COLUMN IF EXISTS store_instagram_description,
    DROP COLUMN IF EXISTS store_whatsapp_number,
    DROP COLUMN IF EXISTS store_whatsapp_description,
    DROP COLUMN IF EXISTS store_whatsapp_message,
    DROP COLUMN IF EXISTS store_opening_hours,
    DROP COLUMN IF EXISTS store_address,
    DROP COLUMN IF EXISTS store_has_member_discount,
    DROP COLUMN IF EXISTS store_member_discount_text;
