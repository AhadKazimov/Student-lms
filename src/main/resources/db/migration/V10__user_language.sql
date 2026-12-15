-- The language each person last used in the LMS (en, az or ru); their emails are written in it.
ALTER TABLE `users`
  ADD COLUMN `language` varchar(2) NOT NULL DEFAULT 'en' COMMENT 'en, az or ru: the language of their emails';
