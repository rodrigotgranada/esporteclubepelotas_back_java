-- V59: Remoção permanente de comentários, reações e denúncias de notícias
DROP TABLE IF EXISTS news_comments CASCADE;
DROP TABLE IF EXISTS news_reactions CASCADE;

ALTER TABLE news_articles
    DROP COLUMN IF EXISTS allow_comments,
    DROP COLUMN IF EXISTS allow_reactions,
    DROP COLUMN IF EXISTS reactions;
