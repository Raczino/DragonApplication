ALTER TABLE IF EXISTS article ADD COLUMN IF NOT EXISTS cover_url VARCHAR(255);
ALTER TABLE IF EXISTS article_to_confirm ADD COLUMN IF NOT EXISTS cover_url VARCHAR(255);
ALTER TABLE IF EXISTS rejected_article ADD COLUMN IF NOT EXISTS cover_url VARCHAR(255);
ALTER TABLE IF EXISTS deleted_article ADD COLUMN IF NOT EXISTS cover_url VARCHAR(255);

-- article_to_confirm.content is TEXT, so confirming an article longer than 255 characters failed here.
ALTER TABLE IF EXISTS article ALTER COLUMN content TYPE TEXT;
