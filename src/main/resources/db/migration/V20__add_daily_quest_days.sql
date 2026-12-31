-- JSON map of daily quest ID to last completion day (UTC days since 1970-01-01).
ALTER TABLE player_profiles ADD COLUMN daily_quest_days TEXT;
