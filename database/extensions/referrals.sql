-- Optional clinical priority metadata; it does not set a waiting-list rank.
CREATE TABLE IF NOT EXISTS ReferralPriorities (
    referralID TEXT NOT NULL PRIMARY KEY REFERENCES Referrals(referralID),
    priority INTEGER NOT NULL CHECK (priority > 0)
) STRICT;
