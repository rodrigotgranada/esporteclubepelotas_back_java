-- V75__make_social_post_article_url_nullable.sql
-- Permite postagens livres nas redes sociais sem vínculo obrigatório com link de matéria

ALTER TABLE social_posts
    ALTER COLUMN article_url DROP NOT NULL;
