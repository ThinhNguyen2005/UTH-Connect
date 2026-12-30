-- Verified official UTH regulation QĐ 260918-06/QĐ-UTH-ĐT (18/09/2026).
-- Source PDF: 40 pages, SHA-256 102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2
-- Section page numbers are physical PDF pages (printed regulation page = PDF page - 2).
-- Article 27 preserves prior cohort rules; do not withdraw QĐ 750/382 or promote
-- unresolved English progression DRAFT rows. No embeddings or external model calls.
-- Do not overwrite prior review decisions if this migration is replayed.
begin;
insert into public.uth_approved_documents (
 id, title, source_url, version, source_sha256, review_status, audience,
 cohort_scope, verified_at, effective_from, effective_until
) values (
 'src-uth-qd260918-06', 'Quyết định 260918-06/QĐ-UTH-ĐT • Quy chế đào tạo trình độ đại học', 'https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf', '260918-06/QĐ-UTH-ĐT (2026)', '102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2', 'APPROVED', 'PUBLIC_STUDENTS', 'ALL_ACTIVE', '2026-12-30T13:33:00Z', '2026-09-18T00:00:00+07:00', null
) on conflict (id) do nothing;
-- Do not append excerpts to an unrelated or changed source under this stable ID.
do $seed$
begin
  if not exists (
    select 1 from public.uth_approved_documents
    where id = 'src-uth-qd260918-06'
      and source_sha256 = '102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2'
      and source_url = 'https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf'
  ) then raise exception 'UTH regulation source identity mismatch'; end if;
end;
$seed$;
insert into public.uth_document_passages (
 id, document_id, procedure_or_topic, section, excerpt, sort_order, cohort_scope,
 covered_facets, search_keywords, review_status
) values
 ('uth-reg26-transition-scope', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 1, PDF tr.40', 'Quy chế này áp dụng đối với các khóa tuyển sinh từ năm 2026 và bắt đầu tổ chức đào tạo từ năm học 2026 – 2027 trở đi, cho tất cả các hình thức đào tạo chính quy và thường xuyên, trừ các trường hợp quy định tại khoản 2 Điều này.', 2000, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'quy che moi 2026 ap dung khoa nao doi tuong dieu 27 chuyen tiep', 'APPROVED'),
 ('uth-reg26-transition-old', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 2, PDF tr.40', 'Các đối tượng sau đây tiếp tục thực hiện theo Quy định đào tạo trình độ đại học ban hành kèm theo Quyết định số 750/QĐ-ĐHGTVT ngày 01 tháng 10 năm 2021, Quyết định số 382/QĐ-ĐHGTVT ngày 14 tháng 4 năm 2023 và các quy định có hiệu lực tại thời điểm thông báo tuyển sinh:', 2001, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'quy che cu 750 382 dieu 27 chuyen tiep thay the', 'APPROVED'),
 ('uth-reg26-transition-exceptions', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 2 điểm a–c, PDF tr.40', 'Các khóa tuyển sinh đã có thông báo tuyển sinh trước ngày 07 tháng 7 năm 2026 và chưa nhập học hoặc chưa tổ chức đào tạo; b) Các khóa đang đào tạo theo hình thức chính quy, vừa làm vừa học, từ xa; c) Chương trình đào tạo từ xa đã công bố, tuyển sinh hoặc đang triển khai;', 2002, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu 27 chuyen tiep ngoai le quy che cu khoa dang hoc tu xa lien ket', 'APPROVED'),
 ('uth-reg26-transition-joint', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 2 điểm d, PDF tr.40', 'Hoạt động liên kết đào tạo đã ký kết, đã tuyển sinh;', 2003, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu 27 chuyen tiep lien ket dao tao da ky da tuyen sinh', 'APPROVED'),
 ('uth-reg26-transition-recognized', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 2 điểm đ, PDF tr.40', 'Kết quả học tập, tín chỉ, học phần, chứng chỉ đã được công nhận, chuyển đổi hoặc miễn trừ.', 2004, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu 27 chuyen tiep cong nhan ket qua tin chi da mien tru', 'APPROVED'),
 ('uth-reg26-transition-favorable', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 3, PDF tr.40', 'Kể từ học kỳ 2 năm học 2026 – 2027, các quy định của Quy chế này có lợi hơn cho sinh viên được xem xét áp dụng đối với sinh viên đang học trên nguyên tắc bảo đảm quyền và lợi ích hợp pháp của sinh viên, các điều kiện bảo đảm chất lượng đào tạo và trách nhiệm giải trình của Trường.', 2005, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu 27 chuyen tiep quy che moi co loi sinh vien dang hoc ky 2 2026 2027', 'APPROVED'),
 ('uth-reg26-mhk', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 1 khoản 4 điểm đ, PDF tr.4 • K2026+ (trừ Điều 27)', 'Mhk là số tín chỉ trung bình một học kỳ chính theo kế hoạch học tập chuẩn, bằng tổng số tín chỉ của CTĐT chia cho số học kỳ chính của thời gian đào tạo chuẩn, làm tròn đến số nguyên gần nhất;', 2006, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'mhk m hk tin chi trung binh hoc ky chinh cong thuc k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-required-prior', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 1 khoản 4 điểm h, PDF tr.4 • K2026+ (trừ Điều 27)', 'Học phần tiên quyết là học phần mà sinh viên phải học và đạt trước khi đăng ký học phần khác có liên quan;', 2007, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan tien quyet dieu kien k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-prior-course', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 1 khoản 4 điểm h (học trước), PDF tr.4 • K2026+ (trừ Điều 27)', 'học phần học trước là học phần mà sinh viên phải học (đạt hoặc chưa đạt) trước khi đăng ký học phần khác có liên quan;', 2008, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan hoc truoc dieu kien dat chua dat k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-parallel-course', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 1 khoản 4 điểm h (song hành), PDF tr.4 • K2026+ (trừ Điều 27)', 'học phần song hành là các học phần được đăng ký học đồng thời trong cùng một học kỳ;', 2009, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'hoc phan song hanh dang ky dong thoi k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-duration-max', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 3 khoản 3 điểm b, PDF tr.8 • K2026+ (trừ Điều 27)', 'Thời gian đào tạo tối đa không vượt quá hai lần (02 lần) thời gian đào tạo theo kế hoạch học tập chuẩn toàn khóa của CTĐT;', 2010, 'K2026_PLUS', array['GENERAL', 'ELIGIBILITY']::text[], 'thoi gian dao tao toi da may nam gap hai lan ke hoach chuan k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-registration', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 1 điểm a, PDF tr.12 • K2026+ (trừ Điều 27)', 'Trước khi bắt đầu mỗi học kỳ, Phòng Đào tạo hướng dẫn sinh viên đăng ký học tập trực tuyến trên Cổng thông tin sinh viên theo kế hoạch học kỳ;', 2011, 'K2026_PLUS', array['WHERE_HOW', 'GENERAL']::text[], 'dang ky hoc phan hoc tap truc tuyen o dau cong thong tin sinh vien k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-registration-rounds', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 1 điểm b, PDF tr.12 • K2026+ (trừ Điều 27)', 'Việc đăng ký học tập được tổ chức thành hai đợt, gồm đợt đăng ký chính thức và đợt đăng ký điều chỉnh. Trong đợt đăng ký điều chỉnh, sinh viên được đăng ký bổ sung hoặc hủy đăng ký học phần;', 2012, 'K2026_PLUS', array['WHERE_HOW', 'GENERAL']::text[], 'dang ky hoc phan may dot chinh thuc dieu chinh huy bo sung k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-registration-result', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 1 điểm c, PDF tr.12 • K2026+ (trừ Điều 27)', 'Kết quả đăng ký học tập chính thức được công bố chậm nhất 01 tuần trước ngày bắt đầu học kỳ.', 2013, 'K2026_PLUS', array['DEADLINE_DURATION', 'GENERAL']::text[], 'ket qua dang ky hoc phan khi nao cong bo k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-registration-eligibility', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 3, PDF tr.13 • K2026+ (trừ Điều 27)', 'Việc đăng ký học phần phải bảo đảm: a) Điều kiện tiên quyết, điều kiện học trước và điều kiện song hành của học phần; b) Yêu cầu về tiến độ học ngoại ngữ, nếu chương trình đào tạo có quy định.', 2014, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'dang ky hoc phan dieu kien tien quyet hoc truoc song hanh ngoai ngu tieng anh k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-max-credits', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm b, PDF tr.14 • K2026+ (trừ Điều 27)', 'Khối lượng tối đa sinh viên được đăng ký trong mỗi học kỳ chính không vượt quá ba phần hai (3/2) khối lượng trung bình một học kỳ theo kế hoạch học tập chuẩn (3/2 Mhk, làm tròn xuống);', 2015, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'dang ky toi da bao nhieu tin chi hoc ky chinh cong thuc mhk gioi han k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-max-credit-good', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm b (loại khá), PDF tr.14 • K2026+ (trừ Điều 27)', 'sinh viên có điểm trung bình chung tích lũy xếp loại khá trở lên được đăng ký vượt mức này nhưng không quá 30 tín chỉ một học kỳ;', 2016, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'dang ky toi da tin chi sinh vien kha gioi xuat sac 30 k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-max-credit-warning', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm b (cảnh báo), PDF tr.14 • K2026+ (trừ Điều 27)', 'sinh viên đang bị cảnh báo học tập từ mức 2 trở lên chỉ được đăng ký tối đa bằng M hk và phải ưu tiên đăng ký các học phần chưa đạt; sinh viên năm học đầu tiên của khóa học học theo kế hoạch học tập chuẩn;', 2017, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'canh bao hoc tap muc 2 muc 3 dang ky toi da bao nhieu tin chi mhk gioi han k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-summer-credit', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm c, PDF tr.14 • K2026+ (trừ Điều 27)', 'Học kỳ phụ không áp dụng khối lượng tối thiểu; khối lượng tối đa được đăng ký trong học kỳ phụ do Phòng Đào tạo công bố trong kế hoạch tổ chức đào tạo trước mỗi học kỳ phụ và bảo đảm phù hợp với thời lượng đào tạo của các học phần và điều kiện thực tế của giảng viên và sinh viên;', 2018, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'hoc ky phu hoc ky he toi da toi thieu tin chi k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-tuition-lock', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 7 (khóa đăng ký), PDF tr.14 • K2026+ (trừ Điều 27)', 'Sinh viên chưa hoàn thành nghĩa vụ học phí theo quy định của Trường bị tạm khóa chức năng đăng ký học tập của học kỳ kế tiếp cho đến khi hoàn thành nghĩa vụ (sinh viên vẫn được tra cứu thông tin, kết quả học tập);', 2019, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'no hoc phi chua dong hoc phi khoa dang ky hoc phan hoc ky ke tiep k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-tuition-unlock', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 7 (mở lại), PDF tr.14 • K2026+ (trừ Điều 27)', 'Phòng Kế hoạch – Tài vụ và Phòng Đào tạo có trách nhiệm mở lại chức năng đăng ký trong 01 ngày làm việc kể từ khi sinh viên hoàn thành nghĩa vụ.', 2020, 'K2026_PLUS', array['DEADLINE_DURATION', 'GENERAL']::text[], 'dong hoc phi mo khoa dang ky hoc phan bao lau 1 ngay lam viec k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-grade-pass-condition', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12 khoản 4 điểm b, PDF tr.20 • K2026+ (trừ Điều 27)', 'Loại đạt không phân mức, áp dụng cho học phần điều kiện, chỉ yêu cầu đạt, không tính vào điểm trung bình học tập: P (từ 5,00 trở lên);', 2021, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem hoc phan dieu kien dat p 5 diem k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-grade-fail', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12 khoản 4 điểm c, PDF tr.20 • K2026+ (trừ Điều 27)', 'Loại không đạt: F (dưới 4,00) đối với học phần tích lũy, quy đổi thành 0; đối với học phần điều kiện, điểm dưới 5,00 là không đạt và ghi là F;', 2022, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'diem rot mon khong dat f hoc phan tich luy dieu kien k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-retake', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12 khoản 5 điểm a, PDF tr.21 • K2026+ (trừ Điều 27)', 'Sinh viên có điểm học phần không đạt phải đăng ký học lại theo khoản 2 Điều 4 Quy chế này ở các học kỳ tiếp theo. Điểm học lại thay thế điểm không đạt trước đó khi tính điểm trung bình chung tích lũy;', 2023, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'hoc lai mon rot diem f tinh diem trung binh k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-improve', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 12 khoản 5 điểm b, PDF tr.21 • K2026+ (trừ Điều 27)', 'sinh viên đã có điểm học phần đạt dưới mức A (từ B+ trở xuống) được phép đăng ký học lại học phần đó (hoặc học phần tương đương, thay thế) để cải thiện điểm. Điểm chính thức của học phần là điểm cao nhất trong các lần học; trường hợp điểm lần học sau thấp hơn thì giữ điểm cao nhất đã đạt;', 2024, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'hoc cai thien diem cao nhat hoc lai diem thap hon k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-credits', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 1 điểm a, PDF tr.23 • K2026+ (trừ Điều 27)', 'Tổng số tín chỉ chưa đạt trong học kỳ vượt quá 50% khối lượng đã đăng ký của học kỳ đó, hoặc tổng số tín chỉ chưa đạt từ đầu khóa học vượt quá 24;', 2025, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'canh bao hoc tap tin chi khong dat rot mon 50 phan tram 24 k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-gpa-term', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 1 điểm b, PDF tr.23 • K2026+ (trừ Điều 27)', 'Điểm trung bình học kỳ đạt dưới 0,80 đối với học kỳ đầu của khóa học, dưới 1,00 đối với các học kỳ tiếp theo;', 2026, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'canh bao hoc tap diem trung binh hoc ky gpa 0 8 1 0 k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-gpa-cum', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 1 điểm c, PDF tr.23 • K2026+ (trừ Điều 27)', 'Điểm trung bình chung tích lũy đạt dưới 1,20 đối với sinh viên trình độ năm thứ nhất; dưới 1,40 đối với trình độ năm thứ hai; dưới 1,60 đối với trình độ năm thứ ba; dưới 1,80 đối với sinh viên các năm tiếp theo;', 2027, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'canh bao hoc tap diem trung binh chung tich luy gpa nam thu nhat hai ba k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-dismissal', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 2 điểm a, PDF tr.23 • K2026+ (trừ Điều 27)', 'Đã bị cảnh báo học tập mức 3 mà tiếp tục bị cảnh báo học tập ở học kỳ chính kế tiếp;', 2028, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'buoc thoi hoc canh bao hoc tap muc 3 lan 4 k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-reset', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 3 điểm a, PDF tr.24 • K2026+ (trừ Điều 27)', 'Mức cảnh báo được ghi nhận theo số lần cảnh báo liên tiếp: cảnh báo mức 1 (lần thứ nhất), cảnh báo mức 2 (lần thứ hai liên tiếp), cảnh báo mức 3 (lần thứ ba liên tiếp). Sinh viên không thuộc diện cảnh báo trong một học kỳ chính thì chuỗi cảnh báo liên tiếp trước đó được xóa;', 2029, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'canh bao hoc tap muc lan lien tiep xoa reset k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-graduation-decision', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 17 khoản 2 điểm c, PDF tr.28 • K2026+ (trừ Điều 27)', 'Chậm nhất 15 ngày làm việc sau ngày kết thúc mỗi đợt xét, Hiệu trưởng ban hành quyết định công nhận tốt nghiệp;', 2030, 'K2026_PLUS', array['DEADLINE_DURATION', 'GENERAL']::text[], 'quyet dinh cong nhan tot nghiep khi nao bao lau 15 ngay lam viec k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-leave-personal-condition', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 18 khoản 2 điểm a, PDF tr.29 • K2026+ (trừ Điều 27)', 'Đã học tối thiểu 01 học kỳ tại Trường và không thuộc các trường hợp bị xem xét buộc thôi học hoặc xem xét kỷ luật;', 2031, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'bao luu nghi hoc tam thoi ly do ca nhan dieu kien k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-leave-personal-duration', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 18 khoản 2 điểm b, PDF tr.29 • K2026+ (trừ Điều 27)', 'Mỗi lần nghỉ không quá 02 học kỳ chính liên tiếp; giữa hai lần nghỉ học tạm thời vì lý do cá nhân, sinh viên phải trở lại học tối thiểu 01 học kỳ chính;', 2032, 'K2026_PLUS', array['DEADLINE_DURATION', 'GENERAL']::text[], 'bao luu nghi hoc tam thoi ly do ca nhan may hoc ky toi da k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-leave-count', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 18 khoản 2 điểm c, PDF tr.29 • K2026+ (trừ Điều 27)', 'Thời gian nghỉ học tạm thời vì lý do cá nhân được tính vào thời gian đào tạo tối đa.', 2033, 'K2026_PLUS', array['GENERAL', 'ELIGIBILITY']::text[], 'bao luu nghi hoc tam thoi ly do ca nhan tinh thoi gian dao tao toi da k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-first-year', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 8 khoản 4, PDF tr.12 • K2026+ (trừ Điều 27)', 'Các học phần được Phòng Đào tạo phối hợp với các Quản lý chương trình trực tiếp xếp lớp cho sinh viên (sinh viên không phải đăng ký) gồm: các học phần của năm học đầu tiên của khóa học;', 2034, 'K2026_PLUS', array['WHERE_HOW', 'GENERAL']::text[], 'tan sinh vien nam nhat tu dang ky hoc phan xep lop k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-adjust-assigned', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 8 khoản 4 (điều chỉnh), PDF tr.12 • K2026+ (trừ Điều 27)', 'Sinh viên được điều chỉnh lớp đã xếp trong thời gian đăng ký điều chỉnh nếu có lý do chính đáng.', 2035, 'K2026_PLUS', array['WHERE_HOW', 'GENERAL']::text[], 'tan sinh vien nam nhat dieu chinh lop da xep k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-min-credits', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm a, PDF tr.14 • K2026+ (trừ Điều 27)', 'Khối lượng tối thiểu sinh viên phải đăng ký trong mỗi học kỳ chính không ít hơn hai phần ba (2/3) khối lượng trung bình một học kỳ theo kế hoạch học tập chuẩn toàn khóa (2/3 Mhk, làm tròn lên),', 2036, 'K2026_PLUS', array['GRADING_CREDITS', 'GENERAL']::text[], 'dang ky toi thieu bao nhieu tin chi hoc ky chinh mhk k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-min-exceptions', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 9 khoản 6 điểm a (ngoại lệ), PDF tr.14 • K2026+ (trừ Điều 27)', 'trừ các trường hợp: học kỳ cuối khóa; sinh viên chỉ còn ít hơn mức tối thiểu số tín chỉ phải học; sinh viên đang học cùng lúc hai chương trình, sinh viên khuyết tật, sinh viên có hoàn cảnh đặc biệt hoặc đang làm việc được Phòng Đào tạo chấp thuận đăng ký thấp hơn;', 2037, 'K2026_PLUS', array['GRADING_CREDITS', 'ELIGIBILITY']::text[], 'dang ky toi thieu tin chi ngoai le cuoi khoa khuyet tat k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-criteria-ab', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 1 điểm a–b, PDF tr.23 • K2026+ (trừ Điều 27)', 'Tổng số tín chỉ chưa đạt trong học kỳ vượt quá 50% khối lượng đã đăng ký của học kỳ đó, hoặc tổng số tín chỉ chưa đạt từ đầu khóa học vượt quá 24; b) Điểm trung bình học kỳ đạt dưới 0,80 đối với học kỳ đầu của khóa học, dưới 1,00 đối với các học kỳ tiếp theo;', 2038, 'K2026_PLUS', array['ELIGIBILITY', 'GRADING_CREDITS']::text[], 'canh bao hoc tap dieu kien rot tin chi diem trung binh hoc ky k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-warning-unregistered', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 14 khoản 1 điểm d, PDF tr.23 • K2026+ (trừ Điều 27)', 'Không đăng ký học tập trong học kỳ chính không có lý do chính đáng theo khoản 7 Điều 9 Quy chế này, hoặc hết thời hạn nghỉ học tạm thời mà không làm thủ tục trở lại học.', 2039, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'canh bao hoc tap khong dang ky hoc phan het bao luu k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-graduation-eligibility-ab', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 17 khoản 1 điểm a–b, PDF tr.27 • K2026+ (trừ Điều 27)', 'Tích lũy đủ số tín chỉ của các học phần theo yêu cầu của CTĐT và được xếp loại học lực theo điểm trung bình chung tích lũy toàn khóa từ trung bình trở lên; b) Tại thời điểm xét tốt nghiệp không đang trong thời gian bị kỷ luật ở mức đình chỉ học tập;', 2040, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu kien xet cong nhan tot nghiep tin chi diem ky luat k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-graduation-eligibility-cd', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 17 khoản 1 điểm c–d, PDF tr.27 • K2026+ (trừ Điều 27)', 'Hoàn thành các học phần điều kiện và đáp ứng đầy đủ chuẩn đầu ra, các yêu cầu cần đạt khác của CTĐT theo quy định tại khoản 5 Điều này; d) Đã hoàn thành nghĩa vụ học phí và các nghĩa vụ khác với Trường.', 2041, 'K2026_PLUS', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu kien xet cong nhan tot nghiep chuan dau ra hoc phi k2026 k26 khoa 2026', 'APPROVED'),
 ('uth-reg26-transition-joint-recognized', 'src-uth-qd260918-06', 'ACADEMIC_REGULATION_PHASE2', 'Điều 27 khoản 2 điểm d–đ, PDF tr.40', 'Hoạt động liên kết đào tạo đã ký kết, đã tuyển sinh; đ) Kết quả học tập, tín chỉ, học phần, chứng chỉ đã được công nhận, chuyển đổi hoặc miễn trừ.', 2042, 'ALL_ACTIVE', array['ELIGIBILITY', 'GENERAL']::text[], 'dieu 27 chuyen tiep lien ket cong nhan tin chi', 'APPROVED')
on conflict (id) do nothing;
-- The new regulation contains linked conditions and cohort exceptions. Keep it
-- out of the existing unrestricted lexical/semantic top-five scoring so it
-- cannot displace older cohort answers or return isolated misleading clauses.
-- The Edge policy route retrieves a complete, bounded group by verified IDs.
create or replace function public.search_uth_regulation_passages(
  p_query text,
  p_limit integer,
  p_query_embedding extensions.vector,
  p_embedding_model text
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
  v_query_dims integer := case
    when p_query_embedding is not null then extensions.vector_dims(p_query_embedding)
    else null
  end;
  v_query_norm real := case
    when p_query_embedding is not null then extensions.vector_norm(p_query_embedding)::real
    else 0::real
  end;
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
  with base_scored as (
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
      extensions.word_similarity(v_clean_query, p.norm_text)::real as trgm_rank,
      case
        when v_query_dims is not null
          and v_query_norm > 0::real
          and p.embedding is not null
          and (p_embedding_model is null or p.embedding_model = p_embedding_model)
          and extensions.vector_dims(p.embedding) = v_query_dims
          and extensions.vector_norm(p.embedding) > 0::real
          then greatest(
            0::real,
            (1.0 - (p.embedding operator(extensions.<=>) p_query_embedding))::real
          )
        else 0::real
      end as sem_sim
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
    where d.id <> 'src-uth-qd260918-06'
  ),
  qualified as (
    select
      b.*,
      (b.hit_ratio * 2.0 + b.fts_rank + b.trgm_rank * 0.5)::real as lex_score,
      (
        b.hit_ratio >= 0.45
        or (b.hit_ratio >= 0.30 and b.trgm_rank >= 0.35)
        or b.trgm_rank >= 0.50
      ) as lex_pass,
      (b.sem_sim >= 0.58) as sem_pass
    from base_scored b
  ),
  ranked as (
    select
      q.*,
      pg_catalog.row_number() over (
        order by q.lex_score desc, q.effective_from desc nulls last, q.sort_order asc, q.id asc
      ) as lex_ord,
      pg_catalog.row_number() over (
        order by q.sem_sim desc, q.effective_from desc nulls last, q.sort_order asc, q.id asc
      ) as sem_ord
    from qualified q
    where q.lex_pass or q.sem_pass
  )
  select
    r.id,
    r.procedure_or_topic,
    r.title,
    r.url,
    r.section,
    r.excerpt,
    r.version,
    r.verified_at,
    r.effective_from,
    r.effective_until,
    r.review_status,
    r.audience,
    r.source_sha256,
    r.cohort_scope,
    r.covered_facets,
    case
      when v_query_dims is null then r.lex_score
      else (
        (case when r.lex_pass then r.lex_score else 0::real end)
        + (case when r.sem_pass then r.sem_sim * 1.8 else 0::real end)
        + (case when r.lex_pass then (15.0 / (60.0 + r.lex_ord))::real else 0::real end)
        + (case when r.sem_pass then (15.0 / (60.0 + r.sem_ord))::real else 0::real end)
      )::real
    end as rank_score
  from ranked r
  order by
    rank_score desc,
    r.effective_from desc nulls last,
    r.verified_at desc,
    r.sort_order asc,
    r.id asc
  limit v_limit;
end;
$$;

create or replace function public.lookup_uth_regulation_2026_passages(p_ids text[])
returns table (
  id text, procedure_or_topic text, title text, url text, section text,
  excerpt text, version text, verified_at timestamptz, effective_from timestamptz,
  effective_until timestamptz, review_status text, audience text,
  source_sha256 text, cohort_scope text, covered_facets text[]
)
language sql
stable
security invoker
set search_path = ''
as $$
  select p.id, p.procedure_or_topic, d.title, d.source_url, p.section, p.excerpt,
    d.version, d.verified_at, d.effective_from, d.effective_until,
    p.review_status, d.audience, d.source_sha256,
    case when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope
      else d.cohort_scope end, p.covered_facets
  from public.uth_document_passages p
  join public.uth_approved_documents d on d.id = p.document_id
  where pg_catalog.cardinality(p_ids) between 1 and 3
    and d.id = 'src-uth-qd260918-06'
    and p.id = any(p_ids)
  order by pg_catalog.array_position(p_ids, p.id);
$$;
revoke all on function public.lookup_uth_regulation_2026_passages(text[]) from public, anon;
grant execute on function public.lookup_uth_regulation_2026_passages(text[]) to authenticated;
commit;
