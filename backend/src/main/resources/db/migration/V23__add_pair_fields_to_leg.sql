ALTER TABLE leg ADD COLUMN pair_id UUID REFERENCES option_pair(id);
ALTER TABLE leg ADD COLUMN pair_role VARCHAR(10);
ALTER TABLE leg ADD CONSTRAINT leg_pair_role_check CHECK (pair_role IN ('SHORT', 'LONG') OR pair_role IS NULL);
