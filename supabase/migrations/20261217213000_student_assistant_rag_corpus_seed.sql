-- ============================================================================
-- UTH Connect — UTH Buddy Phase 2: Verified Production RAG Corpus Seed
-- Migration: 20261217213000_student_assistant_rag_corpus_seed.sql
-- ----------------------------------------------------------------------------
-- 1. Extends uth_vi_norm and search_uth_regulation_passages for UTH student
--    slang abbreviations (no hp, hoc ct, hk, dk chuyen nganh) and particles.
-- 2. Seeds verified UTH academic regulation corpus (1:1 with RAG_Manifest_Export):
--    - src-001-qd750 (APPROVED, K2021_K2025, SHA-256 verified against 31-page PDF):
--      28 APPROVED passages + 4 WITHDRAWN historical passages.
--    - src-002-qd382 (APPROVED, K2021_K2025, SHA-256 verified against 7-page PDF):
--      8 APPROVED passages + 2 DRAFT English-progression passages awaiting SRC-011.
--    - src-019-cert-5464 (DRAFT, ALL_ACTIVE, awaiting full-page HTML SHA-256):
--      3 DRAFT passages pre-validated for one-command SQL promotion.
-- ============================================================================

begin;

-- 1. Extend Vietnamese academic normalization with common student slang -------
create or replace function public.uth_vi_norm(p_input text)
returns text
language plpgsql
immutable
parallel safe
set search_path = ''
as $$
declare
  v text;
begin
  if p_input is null then
    return '';
  end if;

  v := pg_catalog.translate(
    p_input,
    'àáảãạăằắẳẵặâầấẩẫậÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬèéẻẽẹêềếểễệÈÉẺẼẸÊỀẾỂỄỆìíỉĩịÌÍỈĨỊòóỏõọôồốổỗộơờớởỡợÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢùúủũụưừứửữựÙÚỦŨỤƯỪỨỬỮỰỳýỷỹỵỲÝỶỸỴđĐ',
    'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaeeeeeeeeeeeeeeeeeeeeeeiiiiiiiiiioooooooooooooooooooooooooooooooooouuuuuuuuuuuuuuuuuuuuuuyyyyyyyyyydd'
  );
  v := pg_catalog.lower(v);
  v := pg_catalog.regexp_replace(v, '[\u0300-\u036f]+', '', 'g');

  -- Preserve UTH letter-grade tokens with '+' (A+, B+, C+, D+, F+) across punctuation cleanup.
  v := pg_catalog.regexp_replace(v, '(^|[^a-z0-9])([abcdf])\+(?=$|[^a-z0-9])', '\1\2_plus_grade', 'g');
  v := pg_catalog.regexp_replace(v, '[^a-z0-9_]+', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '_', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '\y([abcdf])\s+plus\s+grade\y', '\1+', 'g');

  -- Expand official UTH student/academic abbreviations and bilingual certificate aliases.
  v := pg_catalog.regexp_replace(v, '\ystudent\s+status\s+certificate\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\yproof\s+of\s+enrollment\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\ygxnsv\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\ydkhp\y', 'dang ky hoc phan', 'g');
  v := pg_catalog.regexp_replace(v, '\ydrl\y', 'diem ren luyen', 'g');
  v := pg_catalog.regexp_replace(v, '\ydtbctl\y', 'diem trung binh chung tich luy', 'g');
  v := pg_catalog.regexp_replace(v, '\ykltn\y', 'khoa luan tot nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\ydatn\y', 'do an tot nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\ygdtc\y', 'giao duc the chat', 'g');
  v := pg_catalog.regexp_replace(v, '\yhkdn\y', 'hoc ky doanh nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\yhoc\s+ct\y', 'hoc cai thien', 'g');
  v := pg_catalog.regexp_replace(v, '\y(no|dong|mien|giam|thu|muc|nop)\s+hp\y', '\1 hoc phi', 'g');
  v := pg_catalog.regexp_replace(v, '\yma\s+hp\y', 'ma hoc phan', 'g');
  v := pg_catalog.regexp_replace(v, '\yhk\y', 'hoc ky', 'g');
  v := pg_catalog.regexp_replace(v, '\ydk\s+(hoc phan|mon|tin chi|chuyen nganh|chuyen mon|giay|truc tuyen|online)\y', 'dang ky \1', 'g');
  v := pg_catalog.regexp_replace(v, '\ysv\y', 'sinh vien', 'g');

  return pg_catalog.btrim(pg_catalog.regexp_replace(v, '\s+', ' ', 'g'));
end;
$$;

-- Recompute stored generated columns (norm_text, search_vector) for any pre-existing rows.
update public.uth_document_passages set section = section;

-- 2. Update stopword list in retrieval RPC for conversational slang particles -
create or replace function public.search_uth_regulation_passages(
  p_query text,
  p_limit integer default 5
)
returns table (
  id text,
  procedure_or_topic text,
  title text,
  url text,
  section text,
  excerpt text,
  version text,
  verified_at timestamptz,
  effective_from timestamptz,
  effective_until timestamptz,
  review_status text,
  audience text,
  source_sha256 text,
  cohort_scope text,
  covered_facets text[],
  rank_score real
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_norm text;
  v_limit integer := greatest(1, least(coalesce(p_limit, 5), 5));
  v_has_active boolean := false;
  v_specific_tokens text[];
  v_clean_query text;
  v_tsquery tsquery;
  v_stop text[] := array[
    'da', 'cho', 'em', 'minh', 'toi', 'ban', 'hoi', 'xin', 'voi', 'a', 'nhe', 'nha',
    'vay', 'the', 'nao', 'nhu', 'la', 'gi', 'co', 'khong', 'ko', 'dc', 'duoc', 'thi',
    'o', 'dau', 'bao', 'nhieu', 'may', 'khi', 'hay', 'va', 'hoac', 'cua', 'trong',
    've', 'tai', 'uth', 'buddy', 'oi', 'giup', 'can', 'muon', 'biet', 'tren', 'duoi',
    'sinh', 'vien', 'truong', 'ra', 'ad', 'hong', 'ha', 'ak', 'nay', 'di'
  ];
begin
  select exists (select 1 from public.uth_document_passages) into v_has_active;
  if not v_has_active then
    return;
  end if;

  v_norm := public.uth_vi_norm(pg_catalog.left(coalesce(p_query, ''), 400));
  if v_norm = '' then
    return;
  end if;

  select pg_catalog.array_agg(distinct tok order by tok)
    into v_specific_tokens
  from pg_catalog.unnest(pg_catalog.string_to_array(v_norm, ' ')) as tok
  where tok <> ''
    and (pg_catalog.char_length(tok) >= 2 or tok ~ '^[0-9]+$' or tok ~ '^[bcdf]$')
    and not (tok = any(v_stop));

  if v_specific_tokens is null or pg_catalog.cardinality(v_specific_tokens) = 0 then
    select pg_catalog.array_agg(distinct tok order by tok)
      into v_specific_tokens
    from pg_catalog.unnest(pg_catalog.string_to_array(v_norm, ' ')) as tok
    where tok <> '';
  end if;

  v_clean_query := pg_catalog.array_to_string(v_specific_tokens, ' ');

  select pg_catalog.to_tsquery(
    'simple',
    pg_catalog.string_agg(pg_catalog.quote_literal(tok), ' | ')
  )
    into v_tsquery
  from pg_catalog.unnest(v_specific_tokens) as tok
  where tok ~ '^[a-z0-9+]+$';

  return query
  with scored as (
    select
      p.id,
      p.procedure_or_topic,
      d.title,
      d.source_url as url,
      p.section,
      p.excerpt,
      d.version,
      d.verified_at,
      d.effective_from,
      d.effective_until,
      p.review_status,
      d.audience,
      d.source_sha256,
      case
        when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope
        else d.cohort_scope
      end as cohort_scope,
      p.covered_facets,
      p.sort_order,
      (
        select count(*)::real
        from pg_catalog.unnest(v_specific_tokens) as qt
        where qt = any(pg_catalog.string_to_array(p.norm_text, ' '))
      ) / greatest(pg_catalog.cardinality(v_specific_tokens), 1)::real as hit_ratio,
      case
        when v_tsquery is not null and p.search_vector @@ v_tsquery
          then pg_catalog.ts_rank_cd(p.search_vector, v_tsquery, 32)::real
        else 0::real
      end as fts_rank,
      extensions.word_similarity(v_clean_query, p.norm_text)::real as trgm_rank
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
  )
  select
    s.id,
    s.procedure_or_topic,
    s.title,
    s.url,
    s.section,
    s.excerpt,
    s.version,
    s.verified_at,
    s.effective_from,
    s.effective_until,
    s.review_status,
    s.audience,
    s.source_sha256,
    s.cohort_scope,
    s.covered_facets,
    (s.hit_ratio * 2.0 + s.fts_rank + s.trgm_rank * 0.5)::real as rank_score
  from scored s
  where s.hit_ratio >= 0.45
     or (s.hit_ratio >= 0.30 and s.trgm_rank >= 0.35)
     or s.trgm_rank >= 0.50
  order by
    (s.hit_ratio * 2.0 + s.fts_rank + s.trgm_rank * 0.5) desc,
    s.effective_from desc nulls last,
    s.verified_at desc,
    s.sort_order asc,
    s.id asc
  limit v_limit;
end;
$$;

-- 3. Seed verified UTH approved documents ------------------------------------
insert into public.uth_approved_documents (
  id, title, source_url, version, source_sha256, review_status, audience,
  cohort_scope, verified_at, effective_from, effective_until
) values
  ('src-001-qd750', 'Quyết định 750/QĐ-ĐHGTVT • Quy định đào tạo trình độ đại học chính quy', 'https://daotao.ut.edu.vn/userfiles/files/Quy%20che/Quy%20dinh%20cua%20Truong/2021-Quyet%20dinh%20ban%20hanh%20Quy%20che%20dao%20tao%20tin%20chi%20theo%20thong%20thu%2008.pdf', '750/QĐ-ĐHGTVT (2021)', '7a94dbd015bdba1298493f480194d42f7dca37b18b0781b3a0f3480026efac05', 'APPROVED', 'PUBLIC_STUDENTS', 'K2021_K2025', '2026-12-17T00:00:00+07:00', null, null),
  ('src-002-qd382', 'Quyết định 382/QĐ-ĐHGTVT • Sửa đổi, bổ sung một số điều của Quy định đào tạo trình độ đại học', 'https://daotao.ut.edu.vn/wp-content/uploads/2024/10/382-QD_DHGTVT_0002.pdf', '382/QĐ-ĐHGTVT (2023)', '40c0f7c32cd67438ea0ea0031000a5e7fff002c3f8d09cf87acc33f42c862978', 'APPROVED', 'PUBLIC_STUDENTS', 'K2021_K2025', '2026-12-17T00:00:00+07:00', '2023-04-14T00:00:00+07:00', null),
  ('src-019-cert-5464', 'Hướng dẫn đăng ký nhận các giấy tờ sinh viên', 'https://daotao.ut.edu.vn/huong-dan-dang-ky-nhan-cac-giay-to-sinh-vien/', 'UTH • bài 5464', '094cb840cba4acde9b47148a3666a599b15a07148a26f62354389ffdf78e6359', 'DRAFT', 'PUBLIC_STUDENTS', 'ALL_ACTIVE', '2026-12-17T00:00:00+07:00', null, null)
on conflict (id) do update set
  title = excluded.title,
  source_url = excluded.source_url,
  version = excluded.version,
  source_sha256 = excluded.source_sha256,
  review_status = excluded.review_status,
  audience = excluded.audience,
  cohort_scope = excluded.cohort_scope,
  verified_at = excluded.verified_at,
  effective_from = excluded.effective_from,
  effective_until = excluded.effective_until,
  updated_at = now();

-- 4. Seed 45 verbatim passages (36 APPROVED, 4 WITHDRAWN, 5 DRAFT) -----------
insert into public.uth_document_passages (
  id, document_id, procedure_or_topic, section, excerpt, sort_order,
  cohort_scope, covered_facets, search_keywords, review_status
) values
  ('uth-doc-001', 'src-019-cert-5464', 'STUDENT_CERTIFICATE_REGISTRATION', 'Mục 1 - Cổng đăng ký trực tuyến', 'Sinh viên đăng ký các loại giấy tờ tại trang portal.ut.edu.vn, menu Hỗ trợ trực tuyến/Dịch vụ sinh viên', 10, 'ALL_ACTIVE', array['WHERE_HOW', 'GENERAL']::text[], 'giay xac nhan sinh vien gxnsv dang ky nhan giay to truc tuyen cong portal dich vu ho tro o dau', 'DRAFT'),
  ('uth-doc-002', 'src-019-cert-5464', 'STUDENT_CERTIFICATE_REGISTRATION', 'Mục 2 - Danh mục giấy chứng nhận sinh viên', 'Các giấy chứng nhận sinh viên gồm: giấy xác nhận SV để vay vốn SV, giấy xác nhận SV, giấy xác nhận SV để tạm hoãn nghĩa vụ quân sự, bảng điểm…', 20, 'ALL_ACTIVE', array['WHERE_HOW', 'ELIGIBILITY', 'GENERAL']::text[], 'giay xac nhan sinh vien gxnsv vay von tam hoan nghia vu quan su bang diem giay chung nhan', 'DRAFT'),
  ('uth-doc-003', 'src-019-cert-5464', 'STUDENT_CERTIFICATE_REGISTRATION', 'Mục 3 - Hỗ trợ trực tiếp tại Phòng Đào tạo', 'Đối với các loại giấy chưa được cập nhật, sinh viên liên lạc Phòng Đào tạo tầng trệt, Khu A để được hỗ trợ nhanh chóng.', 30, 'ALL_ACTIVE', array['WHERE_HOW', 'GENERAL']::text[], 'giay chua co tren cong chua duoc cap nhat hoi ai lien he phong dao tao tang tret khu a giay xac nhan sinh vien', 'DRAFT'),
  ('uth-aca-001', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 1, khoản 2; tr. 2', 'Quy định này áp dụng đối với các đơn vị, cá nhân liên quan và sinh viên đại học chính quy của Trường Đại học Giao thông vận tải Thành phố Hồ Chí Minh (sau đây gọi tắt là Trường).', 100, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'quy dinh dao tao ap dung cho doi tuong sinh vien nao dai hoc chinh quy pham vi', 'APPROVED'),
  ('uth-aca-002', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 1 (ý 1 - tín chỉ lý thuyết); tr. 4', 'Một tín chỉ được quy định bằng 15 tiết học lý thuyết trực tiếp trên lớp (hoặc giảng dạy trực tuyến) và 35 giờ tự học, chuẩn bị cá nhân có hướng dẫn;', 200, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'mot 1 tin chi quy doi bao nhieu tiet ly thuyet gio tu hoc thuc hanh', 'APPROVED'),
  ('uth-aca-002-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 1 (ý 2 - thực hành, đồ án); tr. 4', 'hoặc bằng 30 tiết học thực hành, thí nghiệm, thảo luận, hướng dẫn bài tập và 20 giờ tự học, chuẩn bị cá nhân có hướng dẫn; hoặc bằng 50 giờ thực tập tại cơ sở, làm tiểu luận, bài tập lớn, làm đồ án, khóa luận tốt nghiệp.', 201, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'mot 1 tin chi quy doi bao nhieu tiet ly thuyet thuc hanh thi nghiem thuc tap do an khoa luan', 'APPROVED'),
  ('uth-aca-003', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 2; tr. 4', 'Mỗi học phần có một mã số riêng gồm 6 chữ số được thể hiện trong chương trình đào tạo đã được Hiệu trưởng phê duyệt và được bố trí giảng dạy trọn vẹn và phân bố đều trong một học kỳ.', 300, 'K2021_K2025', array['GENERAL']::text[], 'ma hoc phan ma so cau truc bao nhieu 6 chu so chuong trinh dao tao', 'APPROVED'),
  ('uth-aca-004', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 3, điểm c; tr. 4', 'Học phần tiên quyết: là học phần bắt buộc sinh viên phải đăng ký học và có điểm học phần đạt trước khi đăng ký học phần khác có liên quan.', 400, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan tien quyet hoc truoc song hanh khac nhau phan biet dieu kien', 'APPROVED'),
  ('uth-aca-004-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 3, điểm d; tr. 4', 'Học phần học trước: là học phần bắt buộc sinh viên phải đăng ký học và có điểm học phần đạt hoặc chưa đạt trước khi đăng ký học phần khác có liên quan.', 401, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan hoc truoc tien quyet song hanh khac nhau phan biet dieu kien', 'APPROVED'),
  ('uth-aca-004-c', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 4, khoản 3, điểm đ; tr. 5', 'Học phần song hành: là các học phần mà sinh viên có thể đăng ký học đồng thời trong một học kỳ của cùng một năm học.', 402, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan song hanh tien quyet hoc truoc khac nhau phan biet dong thoi', 'APPROVED'),
  ('uth-aca-005-old', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 2 (bản cũ hết hiệu lực); tr. 8', 'Đối với các học phần chuyên môn, sinh viên phải hoàn thành chương trình tiếng Anh tổng quát cấp độ A2.2 tại trường Đại học Giao thông vận tải thành phố Hồ Chí Minh hoặc tương đương mới được đăng ký.', 500, 'K2021_K2025', array['ELIGIBILITY']::text[], 'a2 2 tieng anh hoc phan chuyen mon ban cu', 'WITHDRAWN'),
  ('uth-aca-005-old-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 1 (bản cũ hết hiệu lực); tr. 8', 'Riêng sinh viên trúng tuyển nhập trường của một khóa tuyển sinh, trong hai học kỳ chính của năm học đầu tiên của chương trình đào tạo, học theo bố trí thời khóa biểu của Phòng Đào tạo mà không phải đăng ký học phần.', 501, 'K2021_K2025', array['WHERE_HOW', 'ELIGIBILITY']::text[], 'hai hoc ky chinh dau tien khong phai dang ky hoc phan ban cu', 'WITHDRAWN'),
  ('uth-aca-005', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 1 (ý 1 - đăng ký trực tuyến); tr. 2', 'Sinh viên thực hiện đăng ký học phần bằng hình thức trực tuyến thông qua tài khoản cá nhân trên trang thông tin sinh viên theo kế hoạch đăng ký học phần của Trường.', 510, 'K2021_K2025', array['WHERE_HOW', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky hoc phan o dau truc tuyen tai khoan trang thong tin dieu kien', 'APPROVED'),
  ('uth-aca-005-b', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 1 (ý 2 - học kỳ chính đầu tiên); tr. 2', 'Đối với sinh viên trúng tuyển nhập trường của một khóa tuyển sinh, trong học kỳ chính đầu tiên của chương trình đào tạo, học theo bố trí thời khóa biểu của Phòng Đào tạo mà không phải đăng ký học phần.', 511, 'K2021_K2025', array['WHERE_HOW', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky hoc phan o dau dieu kien hoc ky chinh dau tien tan sinh vien thoi khoa bieu', 'APPROVED'),
  ('uth-aca-005-c', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 2 (ý 1 - điều kiện học phần); tr. 2', 'Việc đăng ký các học phần phải bảo đảm điều kiện về học phần học trước, học phần tiên quyết, học phần song hành và thứ tự bố trí các học phần của kế hoạch học tập chuẩn trong các chương trình đào tạo.', 512, 'K2021_K2025', array['WHERE_HOW', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky hoc phan o dau theo dieu kien nao tien quyet hoc truoc song hanh ke hoach hoc tap', 'APPROVED'),
  ('uth-aca-005-d', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 2 (ý 2 - đối tượng tiếng Anh); tr. 2', 'Sinh viên đại học chính quy các chương trình đào tạo hệ chuẩn (đại trà) ngoại trừ ngành Ngôn ngữ Anh,', 513, 'K2021_K2025', array['ELIGIBILITY']::text[], 'tieng anh tong quat dang ky hoc phan chuyen nganh he chuan dai tra', 'DRAFT'),
  ('uth-aca-005-e', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 2 (ý 3 - tiến độ tiếng Anh); tr. 2', 'phải đạt được các cấp độ theo tiến độ học tập trong quy định học Tiếng Anh tổng quát của Trường (trừ các trường hợp được miễn học) thì mới được đăng ký các học phần chuyên ngành ở các học kỳ tiếp theo.', 514, 'K2021_K2025', array['ELIGIBILITY']::text[], 'tieng anh tong quat cap do tien do dang ky hoc phan chuyen nganh', 'DRAFT'),
  ('uth-aca-006', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 4 (ý 1 - tối đa 20 tín chỉ); tr. 8', 'Khối lượng học tập tối đa mà mỗi sinh viên được phép đăng ký trong mỗi học kỳ chính không vượt quá 20 tín chỉ cần phải tích lũy và áp dụng với sinh viên được xếp loại học tập từ trung bình trở lên.', 600, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky toi da toi thieu bao nhieu tin chi hoc ky chinh 20 tin chi khoi luong hoc tap', 'APPROVED'),
  ('uth-aca-006-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 4 (ý 2 - học yếu, cảnh báo 14 tín chỉ); tr. 8–9', 'Các sinh viên xếp loại học tập yếu và bị cảnh báo học tập cần ưu tiên đăng ký các học phần phải học lại trước (nếu có thể) và khối lượng học tập tối đa mà mỗi sinh viên được phép đăng ký trong mỗi học kỳ chính không vượt quá 14 tín chỉ cần phải tích lũy.', 601, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky toi da bao nhieu tin chi hoc ky chinh canh bao hoc tap xep loai yeu 14 tin chi', 'APPROVED'),
  ('uth-aca-006-c', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 3 (ý 1 - tối thiểu 12 tín chỉ); tr. 8', 'Khối lượng học tập tối thiểu mà mỗi sinh viên phải đăng ký trong mỗi học kỳ chính không ít hơn 12 tín chỉ cần phải tích lũy (trừ học kỳ cuối cùng của khóa học) áp dụng với sinh viên đang trong thời gian hoàn thành khóa học của kế hoạch học tập chuẩn trong các chương trình đào tạo', 602, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'dang ky toi thieu toi da bao nhieu tin chi hoc ky chinh 12 tin chi khoi luong hoc tap', 'APPROVED'),
  ('uth-aca-006-d', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9, khoản 3 (ý 2 - tham chiếu kế hoạch chuẩn); tr. 8', 'được quy định tại Khoản 4 Điều 2 trong Quy định này.', 603, 'K2021_K2025', array['GENERAL']::text[], 'khoi luong hoc tap toi thieu ke hoach hoc tap chuan khoan 4 dieu 2', 'APPROVED'),
  ('uth-aca-007', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 1 (quy tắc chung học lại); tr. 9', 'Sinh viên có học phần bị điểm F+, F phải đăng ký học lại ở các học kỳ tiếp theo gần nhất có thể cho đến khi đạt điểm A, B+, B, C+, C, D+, D.', 700, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'hoc lai hoc cai thien rot mon f+ f diem dat', 'APPROVED'),
  ('uth-aca-007-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 3; tr. 9', 'Sinh viên được quyền đăng ký học cải thiện điểm đối với các học phần cần phải tích lũy đã có kết quả đạt điểm C+, C, D+, D.', 701, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'hoc cai thien hoc lai rot f+ diem c+ c d+ d', 'APPROVED'),
  ('uth-aca-007-c', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 5; tr. 10', 'Điểm của tất cả các lần học đều được ghi trong bảng điểm theo học kỳ; kết quả cao nhất trong các lần học sẽ được chọn để tính vào điểm trung bình chung tích lũy.', 702, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'hoc lai hoc cai thien chon diem cao nhat trung binh chung tich luy bang diem', 'APPROVED'),
  ('uth-aca-007-e', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 1, điểm a; tr. 9', 'Sinh viên có học phần bắt buộc bị điểm F+, F phải đăng ký học lại học phần đó hoặc học phần thay thế, tương đương được quy định tại Khoản 3 Điều 4 trong Quy định này;', 703, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'hoc phan bat buoc rot f+ f hoc lai thay the tuong duong', 'APPROVED'),
  ('uth-aca-007-d', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 1, điểm b; tr. 9', 'Sinh viên có học phần tự chọn bị điểm F+, F phải đăng ký học lại học phần đó hoặc học đổi sang học phần tự chọn tương đương khác hoặc học phần thay thế, tương đương theo quy định tại Khoản 3 Điều 4 trong Quy định này.', 704, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'hoc phan tu chon rot f+ f hoc lai doi mon tuong duong', 'APPROVED'),
  ('uth-aca-007-f', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 2; tr. 9', 'Đối với học phần cốt lõi được quy định tại điểm e khoản 3 Điều 4 của Quy định này nếu sinh viên có điểm học phần chưa đạt mức quy định thì phải đăng ký học lại học phần đó cho đến khi nào đạt được mức điểm học phần quy định trong chương trình đào tạo.', 705, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'hoc phan cot loi chua dat muc diem hoc lai', 'APPROVED'),
  ('uth-aca-007-g', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 4 (ý 1 - bắt buộc học cải thiện); tr. 10', 'Sinh viên phải đăng ký học cải thiện một hoặc một số học phần cần phải tích lũy đã có kết quả đạt điểm C+, C, D+, D trong trường hợp đã tích lũy đủ khối lượng tín chỉ cần phải tích lũy của chương trình đào tạo', 706, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'bat buoc hoc cai thien du tin chi diem tich luy thap hon duoi 2 00', 'APPROVED'),
  ('uth-aca-007-h', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 10, khoản 4 (ý 2 - ngưỡng tích lũy 2.00); tr. 10', 'nhưng có điểm chung bình chung tích lũy khóa học thấp hơn 2.00 cho đến khi đạt được điểm chung bình chung tích lũy khóa học từ 2.00 trở lên.', 707, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'bat buoc hoc cai thien diem trung binh chung tich luy thap hon duoi 2 00', 'APPROVED'),
  ('uth-aca-008', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 13, khoản 2 (làm tròn điểm học phần); tr. 11', 'Điểm học phần là tổng điểm tất cả các điểm đánh giá bộ phận của học phần nhân với trọng số tương ứng. Điểm học phần làm tròn đến một chữ số thập phân, sau đó được chuyển thành điểm chữ và phân loại như sau:', 800, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem hoc phan bao nhieu xep loai dat lam tron 1 chu so thap phan diem chu a b+ b c+ c d+ d f+ f 0 2 3 4 5 6 7 8 9 10', 'APPROVED'),
  ('uth-aca-008-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 13, khoản 2, điểm a; tr. 11', 'a) Loại đạt (được tính vào điểm trung bình chung tích lũy): A (8,5 – 10) : Giỏi; B+ (8,0 – 8,4), B (7,0 – 7,9) : Khá; C+ (6,0 – 6,9), C (5,5 – 5,9) : Trung bình; D+ (5,0 – 5,4), D (4,0 – 4,9) : Trung bình yếu.', 801, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem hoc phan bao nhieu xep loai dat qua mon diem chu a b+ b c+ c d+ d f+ 0 2 3 4 5 6 7 8 9 10', 'APPROVED'),
  ('uth-aca-008-c', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 13, khoản 2, điểm b; tr. 11', 'b) Loại không đạt: F+ (2,1 – 3,9), F (0 – 2,0) : Kém.', 802, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem hoc phan xep loai khong dat rot mon diem chu d f+ f kem 0 2 3 4 5 6 7 8 9 10', 'APPROVED'),
  ('uth-aca-008-d', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 13, khoản 1; tr. 11', 'Điểm đánh giá bộ phận và điểm thi kết thúc học phần được chấm theo thang điểm 10 (hệ 10), làm tròn đến một chữ số thập phân.', 803, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem danh gia bo phan diem thi ket thuc thang diem 10 lam tron mot chu so thap phan', 'APPROVED'),
  ('uth-aca-009-old', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 4 (bản cũ hết hiệu lực); tr. 11', 'Khi việc thi kết thúc học phần thực hiện theo hình thức trực tuyến, điểm thi kết thúc học phần có trọng số không vượt quá 50% trong điểm học phần.', 900, 'K2021_K2025', array['GRADING_CREDITS']::text[], 'thi truc tuyen 50 ban cu', 'WITHDRAWN'),
  ('uth-aca-009-old-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 1, điểm b (bản cũ hết hiệu lực); tr. 11', 'Điểm thi kết thúc học phần: điểm thi kết thúc học phần là bắt buộc cho mọi trường hợp và chiếm trọng số không nhỏ hơn 50% trong điểm học phần.', 901, 'K2021_K2025', array['GRADING_CREDITS']::text[], 'trong so diem thi ket thuc hoc phan 50 ban cu', 'WITHDRAWN'),
  ('uth-aca-009-d', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 2, điểm b; tr. 3', 'Điểm thành phần gồm có: Điểm quá trình có trọng số không vượt quá 70% điểm học phần; điểm kết thúc học phần chiếm tỷ trọng còn lại;', 910, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem thi ket thuc hoc phan diem qua trinh chiem ty trong trong so toi thieu toi da bao nhieu 70', 'APPROVED'),
  ('uth-aca-009', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 3 (ý 1 - giới hạn 50% trực tuyến); tr. 3', 'Hình thức đánh giá trực tuyến được áp dụng bảo đảm trung thực, công bằng và khách quan như đánh giá trực tiếp, đồng thời đóng góp không quá 50% trọng số điểm học phần.', 911, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'danh gia thi truc tuyen online bao ve do an khoa luan hon 50 trong so diem thi ket thuc hoc phan ty trong', 'APPROVED'),
  ('uth-aca-009-b', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 3 (ý 2 - ngoại lệ đồ án, khóa luận); tr. 3', 'Riêng việc tổ chức bảo vệ và đánh giá đồ án, khóa luận được thực hiện trực tuyến với trọng số cao hơn khi đáp ứng thêm các điều kiện sau đây:', 912, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'bao ve do an khoa luan truc tuyen online hon 50 trong so cao hon dieu kien', 'APPROVED'),
  ('uth-aca-009-c', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 3, điểm a–c; tr. 3', 'a) Việc đánh giá được thực hiện thông qua một hội đồng chuyên môn gồm ít nhất 3 thành viên; b) Hình thức bảo vệ và đánh giá trực tuyến được sự đồng thuận của các thành viên hội đồng và người học; c) Diễn biến của buổi bảo vệ trực tuyến được ghi hình, ghi âm đầy đủ và lưu trữ.', 913, 'K2021_K2025', array['GRADING_CREDITS', 'ELIGIBILITY', 'GENERAL']::text[], 'bao ve do an khoa luan truc tuyen online hon 50 ba 3 dieu kien hoi dong ghi hinh ghi am', 'APPROVED'),
  ('uth-aca-009-e', 'src-002-qd382', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12, khoản 4, điểm d; tr. 3', 'Trường hợp sinh viên có điểm quá trình hoặc điểm kết thúc học phần là điểm 0 (vì lý do vắng hoặc kết quả đánh giá được 0 điểm), điểm học phần được tính tối đa 3,9 theo thang điểm 10 (điểm không đạt).', 914, 'K2021_K2025', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem qua trinh diem thi ket thuc hoc phan bang 0 vang thi toi da 3 9 khong dat ty trong', 'APPROVED'),
  ('uth-aca-010', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 16, khoản 1 (ý 3 - các điều kiện xét); tr. 13', '- Không có học phần cần phải tích lũy nào bị điểm F+, F; - Có điểm trung bình chung tích lũy từ 2.00 trở lên; - Các điều kiện khác (nếu có) được quy định trong các chương trình đào tạo.', 1000, 'K2021_K2025', array['ELIGIBILITY', 'GRADING_CREDITS', 'GENERAL']::text[], 'dieu kien bo tri lam khoa luan do an tot nghiep thi tot nghiep 2 00 khong f+ f', 'APPROVED'),
  ('uth-aca-010-b', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 16, khoản 1 (ý 1 - hoàn thành học phần trước); tr. 13', 'Sinh viên sau khi hoàn thành việc học và có kết quả học tập của tất cả các học phần phải tích lũy được bố trí học trước học phần khóa luận tốt nghiệp/ đồ án tốt nghiệp/ thi tốt nghiệp hoặc các học phần học thay thế khóa luận tốt nghiệp', 1001, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu kien bo tri lam khoa luan do an tot nghiep hoan thanh hoc phan truoc', 'APPROVED'),
  ('uth-aca-010-c', 'src-001-qd750', 'ACADEMIC_REGULATION_PHASE2', 'Điều 16, khoản 1 (ý 2 - thời điểm bố trí); tr. 13', 'của kế hoạch học tập chuẩn trong các chương trình đào tạo sẽ được bố trí làm khóa luận tốt nghiệp/ đồ án tốt nghiệp/ thi tốt nghiệp hoặc học các học phần học thay thế khóa luận tốt nghiệp trong học kỳ sau khi đáp ứng các điều kiện sau:', 1002, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu kien bo tri lam khoa luan do an tot nghiep ke hoach hoc tap chuan', 'APPROVED'),
  ('uth-aca-011', 'src-001-qd750', 'TUITION_AND_SCHOLARSHIP', 'Điều 14, khoản 3 (ý 1 - tạm ngừng đăng ký học phần); tr. 12', 'Sinh viên chưa hoàn thành việc đóng học phí trong học kỳ sẽ bị tạm ngừng đăng ký học phần của học kỳ kế tiếp;', 1100, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'no hoc phi chua hoan thanh dong hoc phi anh huong tam ngung dang ky hoc phan hoc ky sau ke tiep', 'APPROVED'),
  ('uth-aca-011-b', 'src-001-qd750', 'TUITION_AND_SCHOLARSHIP', 'Điều 14, khoản 3 (ý 2 - hủy tạm ngừng sau đóng học phí); tr. 12', 'sau khi hoàn thành việc đóng học phí sinh viên sẽ được hủy bỏ việc tạm ngừng đăng ký học phần để thực hiện đăng ký học phần và phải chịu hoàn toàn trách nhiệm về các vấn đề phát sinh trong việc đăng ký học phần và khối lượng học tập.', 1101, 'K2021_K2025', array['ELIGIBILITY', 'GENERAL']::text[], 'no hoc phi chua hoan thanh sau khi dong hoc phi huy bo tam ngung dang ky hoc phan hoc ky sau ke tiep', 'APPROVED')
on conflict (id) do update set
  document_id = excluded.document_id,
  procedure_or_topic = excluded.procedure_or_topic,
  section = excluded.section,
  excerpt = excluded.excerpt,
  sort_order = excluded.sort_order,
  cohort_scope = excluded.cohort_scope,
  covered_facets = excluded.covered_facets,
  search_keywords = excluded.search_keywords,
  review_status = excluded.review_status,
  updated_at = now();

-- 5. Re-assert least-privilege execution grants on replaced functions ---------
revoke all on function public.uth_vi_norm(text) from public, anon;
grant execute on function public.uth_vi_norm(text) to authenticated, service_role;

revoke all on function public.search_uth_regulation_passages(text, integer) from public, anon;
grant execute on function public.search_uth_regulation_passages(text, integer) to authenticated, service_role;

commit;
