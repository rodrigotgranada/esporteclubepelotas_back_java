-- V68: Adiciona modo de clique (somente botão ou imagem inteira) e opção de exibir/ocultar botão em promoções
ALTER TABLE public.promotions
    ADD COLUMN IF NOT EXISTS click_mode VARCHAR(20) NOT NULL DEFAULT 'BUTTON_ONLY',
    ADD COLUMN IF NOT EXISTS show_button BOOLEAN NOT NULL DEFAULT TRUE;
