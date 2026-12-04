-- 아이디·비밀번호 가입 (auth_provider = LOCAL). 아이디·비밀번호를 잊었을 때 인증번호를 보낼 이메일도 받는다.
-- 소셜 로그인 회원은 세 칸 모두 비어 있다. 탈퇴하면 세 칸을 비워 같은 아이디·이메일로 다시 가입할 수 있게 한다.
ALTER TABLE member
    ADD COLUMN login_id      TEXT,   -- 소문자로 저장
    ADD COLUMN password_hash TEXT,   -- BCrypt
    ADD COLUMN email         TEXT;   -- 소문자로 저장
CREATE UNIQUE INDEX uq_member_login_id ON member (login_id) WHERE login_id IS NOT NULL;
CREATE UNIQUE INDEX uq_member_email ON member (email) WHERE email IS NOT NULL;
