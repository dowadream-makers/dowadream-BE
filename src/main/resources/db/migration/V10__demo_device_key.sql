-- 시연 장치 demo-1의 키를 보드에 실제로 넣은 키로 교체 (2026-12-06). 원문은 저장하지 않고 SHA-256만.
UPDATE device SET key_hash = '819d3a0df168e9ebf61c82fcf4ce36e74c188643477b19419437ee9aaae1b47d' WHERE id = 'demo-1';
