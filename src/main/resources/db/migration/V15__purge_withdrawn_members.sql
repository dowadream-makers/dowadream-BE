-- 이미 탈퇴한 회원에게 남아 있던 개인정보를 지움 (앞으로의 탈퇴는 MemberService.withdraw가 같은 방식으로 지움)
UPDATE help_request SET status = 'CANCELED'
 WHERE status IN ('OPEN', 'MATCHED') AND requester_id IN (SELECT id FROM member WHERE deleted_at IS NOT NULL);
UPDATE help_request SET place = '(탈퇴한 회원)', memo = NULL, contact = NULL, lat = NULL, lng = NULL
 WHERE requester_id IN (SELECT id FROM member WHERE deleted_at IS NOT NULL);
UPDATE help_request SET status = 'OPEN', helper_id = NULL, matched_at = NULL
 WHERE status = 'MATCHED' AND helper_id IN (SELECT id FROM member WHERE deleted_at IS NOT NULL);
UPDATE document_log SET member_id = NULL WHERE member_id IN (SELECT id FROM member WHERE deleted_at IS NOT NULL);
DELETE FROM member_favorite WHERE member_id IN (SELECT id FROM member WHERE deleted_at IS NOT NULL);
UPDATE member
   SET nickname = '탈퇴한 회원', provider_id = 'withdrawn-' || id, login_id = NULL, password_hash = NULL, email = NULL,
       role = NULL, school_name = NULL, school_level = NULL
 WHERE deleted_at IS NOT NULL;
