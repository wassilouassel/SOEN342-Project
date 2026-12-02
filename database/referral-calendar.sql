-- Bind :referralType to 'SPECIALTY' or 'PROFESSIONAL' and :fromDateTime to
-- the inclusive clinic-local midnight (YYYY-MM-DDT00:00:00). The caller
-- checks authorization and supplies today's date if the start date is omitted.
-- Only collect fields needed to build a calendar event. Derive its external UID
-- from appointmentID in the gateway; do not export internal IDs or referral details.
SELECT a.appointmentID, a.dateTime, a.endTime
FROM Appointments AS a
JOIN Referrals AS r ON r.referralID = a.referralID
WHERE r.referralType = :referralType
  AND a.dateTime >= :fromDateTime
  AND a.status IN ('requested', 'confirmed', 'rescheduled')
ORDER BY a.dateTime, a.appointmentID;
