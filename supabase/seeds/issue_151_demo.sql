-- Issue #151. Chỉ dùng với cơ sở dữ liệu QA do issue151_demo_smoke.mjs khởi tạo.
begin;

do $$
begin
  if to_regclass('issue151_qa.local_fixture') is null then
    raise exception 'Run the issue #151 local QA verifier instead of applying this seed to a shared database';
  end if;
  if exists (
    select 1 from pg_trigger
    where tgrelid = 'public.notifications'::regclass
      and not tgisinternal and tgenabled in ('O', 'A', 'R')
      and (tgname ilike '%dispatch%' or tgname ilike '%webhook%')
  ) then
    raise exception 'Issue #151 demo data must not run with notification dispatch enabled';
  end if;
end
$$;

delete from public.notifications
where user_id is null and recipient_id is null
  and lower(btrim(title)) in (
    'khám sk toàn server', 'test 3', 't', 'test', 'test chung #1',
    'thì giữa kỳ môn gt1', 'hoi nghi chuyen de', 'thay doi lop hoc qua h999', 'giao lưu thần tượng'
  );

with demo(n, category, title, summary, content, author, pinned) as (
  values
    (1, 'ACADEMIC', 'Xác nhận kế hoạch học tập học kỳ II',
     'Sinh viên rà soát học phần và gửi yêu cầu điều chỉnh nếu phát hiện sai sót.',
     'Từ 08:00 ngày 14/12 đến 17:00 ngày 18/12/2026, sinh viên khóa 2024–2026 mở mục Kế hoạch học tập trên Cổng đào tạo để đối chiếu mã học phần và lớp. Nếu có sai sót, trao đổi với cố vấn học tập hoặc quầy Phòng Đào tạo tại cơ sở Nguyễn Tất Thành. Xem hướng dẫn tại https://daotao.ut.edu.vn/.',
     'Phòng Đào tạo', false),
    (2, 'ACADEMIC', 'Hỗ trợ đăng ký học phần tại cơ sở Quang Trung',
     'Sinh viên cần hỗ trợ đăng ký học phần có thể đến bàn tư vấn tại cơ sở Quang Trung.',
     'Bàn tư vấn mở từ 08:30 đến 11:30 ngày 19/12/2026 tại sảnh khu giảng đường cơ sở Quang Trung. Sinh viên mang thẻ và chuẩn bị danh sách mã học phần cần tư vấn. Kiểm tra trạng thái học phần trên Cổng đào tạo trước khi đến.',
     'Phòng Đào tạo', false),
    (3, 'EXAMINATION', 'Công bố lịch thi kết thúc học phần học kỳ I',
     'Sinh viên kiểm tra giờ thi, địa điểm và phòng thi theo nhóm học phần.',
     'Lịch thi minh họa mở tra cứu lúc 09:00 ngày 16/12/2026. Sinh viên vào mục Lịch thi trên Cổng đào tạo, đối chiếu đúng cơ sở và đến trước giờ thi 30 phút. Mang thẻ sinh viên và liên hệ Phòng Khảo thí nếu trùng lịch.',
     'Phòng Khảo thí & ĐBCL', true),
    (4, 'EXAMINATION', 'Tiếp nhận đề nghị phúc khảo kết quả thi',
     'Sinh viên có nhu cầu phúc khảo chuẩn bị mã học phần và thông tin ca thi.',
     'Cửa sổ minh họa từ 08:00 ngày 11/01 đến 16:00 ngày 15/01/2027. Sinh viên mở mục Yêu cầu phúc khảo trên Cổng đào tạo, chọn đúng học phần và lưu mã hồ sơ để theo dõi. Quầy hỗ trợ đặt tại khu hành chính cơ sở Nguyễn Tất Thành.',
     'Phòng Khảo thí & ĐBCL', false),
    (5, 'TUITION', 'Đối chiếu học phí học kỳ II trước hạn thanh toán',
     'Sinh viên đối chiếu số tín chỉ và tình trạng ghi nhận học phí trên tài khoản.',
     'Từ ngày 18/12/2026 đến 17:00 ngày 08/01/2027, sinh viên xem mục Học phí trên Cổng đào tạo. Nếu số tín chỉ hoặc trạng thái chưa khớp, gửi yêu cầu hỗ trợ tại quầy Phòng Tài chính - Kế toán cơ sở Nguyễn Tất Thành. Tin minh họa này không yêu cầu chuyển tiền.',
     'Phòng Tài chính - Kế toán', true),
    (6, 'TUITION', 'Hướng dẫn tra cứu chứng từ học phí',
     'Sinh viên có thể đối chiếu chứng từ của học kỳ I theo mã giao dịch.',
     'Từ 08:00 ngày 22/12/2026, sinh viên mở mục Chứng từ học phí trên Cổng đào tạo. Khi chưa thấy chứng từ, chuẩn bị mã sinh viên, học kỳ và thời điểm giao dịch để được hỗ trợ tại cơ sở Quang Trung trong giờ hành chính.',
     'Phòng Tài chính - Kế toán', false),
    (7, 'ACTIVITIES', 'Ngày hội câu lạc bộ và kỹ năng sinh viên',
     'Sinh viên tìm hiểu các câu lạc bộ và tham gia hoạt động trải nghiệm theo khung giờ.',
     'Ngày hội minh họa diễn ra từ 08:00 đến 11:30 ngày 20/12/2026 tại sân sinh hoạt cơ sở Nguyễn Tất Thành. Sinh viên xem sơ đồ gian hàng tại bàn hướng dẫn và đăng ký ca trải nghiệm khi đến. Mang thẻ sinh viên để được hỗ trợ.',
     'Đoàn Thanh niên - Hội Sinh viên UTH', false),
    (8, 'ACTIVITIES', 'Tập huấn kỹ năng làm việc nhóm cho tân sinh viên',
     'Buổi tập huấn có thực hành phân công, trao đổi và phản hồi trong nhóm.',
     'Buổi tập huấn minh họa bắt đầu lúc 14:00 ngày 23/12/2026 tại phòng sinh hoạt sinh viên cơ sở TP. Thủ Đức. Tân sinh viên xem hướng dẫn tại Tiện ích → Lịch sự kiện và có mặt trước 15 phút để nhận tài liệu.',
     'Đoàn Thanh niên - Hội Sinh viên UTH', false),
    (9, 'GENERAL', 'Lịch hỗ trợ sinh viên tại ba cơ sở trong tuần cuối tháng 12',
     'Cập nhật khung giờ hỗ trợ thủ tục sinh viên tại từng cơ sở.',
     'Từ ngày 28 đến 31/12/2026, bàn hỗ trợ tại cơ sở Nguyễn Tất Thành, Quang Trung và TP. Thủ Đức phục vụ từ 08:00 đến 11:30. Sinh viên mang thẻ, chuẩn bị mã hồ sơ và kiểm tra danh sách giấy tờ trước khi đến.',
     'Phòng Công tác Sinh viên', false),
    (10, 'GENERAL', 'Hướng dẫn cập nhật thông tin liên hệ sinh viên',
     'Sinh viên rà soát email trường và số điện thoại để tiện nhận thông báo.',
     'Sinh viên kiểm tra thông tin trong mục Hồ sơ trước 17:00 ngày 25/12/2026. Nếu trường thông tin bị khóa, đến bàn Phòng Công tác Sinh viên tại cơ sở đang học với thẻ sinh viên để được hướng dẫn. Không gửi số giấy tờ qua kênh công khai.',
     'Phòng Công tác Sinh viên', false)
)
insert into public.notifications (id, category, title, summary, content, author, published_at, is_pinned)
select ('15100000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       category::public.notification_category, title, summary,
       content || E'\n\nThông tin và thời gian trong tin này là dữ liệu minh họa trên môi trường thử nghiệm.',
       author, statement_timestamp() - make_interval(mins => n), pinned
from demo
on conflict (id) do update set
  category = excluded.category, title = excluded.title, summary = excluded.summary,
  content = excluded.content, author = excluded.author, is_pinned = excluded.is_pinned;

with demo(previous_id, video_id, sort_order, title, description, campus) as (
  values
    ('naeaYcV18wc', 's_frCCnVmHU', 1, 'Dạo một vòng khuôn viên UTH',
     'Khám phá các góc sinh hoạt, học tập và chụp ảnh quen thuộc trong trường qua video ngắn của UTH.',
     'Toàn trường'),
    ('wb8-3c1F57A', '27TrvOlYP_U', 2, 'Không khí Ngày hội Sinh viên UTH',
     'Nhìn lại không khí giao lưu và hoạt động cộng đồng trong Ngày hội Sinh viên.',
     'Toàn trường'),
    ('AzbOuE8u090', '4aQBRPxk-g8', 3, 'Gợi ý phương pháp học tập cho tân sinh viên UTH',
     'Những gợi ý để sinh viên mới chủ động sắp xếp việc học và thích nghi với môi trường đại học.',
     'Toàn trường'),
    ('wh4Mn3fpJrE', 'Ym_p_0VIoDs', 4, 'Phòng mô phỏng buồng lái và điều động tại UTH',
     'Tìm hiểu không gian thực hành mô phỏng hàng hải tại giảng đường phường Phước Thắng.',
     'Giảng đường Phước Thắng')
), replaced as (
  update public.reels_videos as reel
  set youtube_video_id = demo.video_id, title = demo.title, description = demo.description,
      author_name = 'Trường Đại học Giao thông vận tải TP. Hồ Chí Minh',
      campus = demo.campus, sort_order = demo.sort_order, aspect_ratio = '9:16',
      direct_video_url = null, is_published = true
  from demo
  where reel.youtube_video_id = demo.previous_id
  returning reel.youtube_video_id
)
insert into public.reels_videos (
  id, youtube_video_id, title, description, author_name, campus, sort_order,
  aspect_ratio, is_published, created_at
)
select ('15100000-0000-4000-9000-' || lpad(demo.sort_order::text, 12, '0'))::uuid,
       demo.video_id, demo.title, demo.description, 'Trường Đại học Giao thông vận tải TP. Hồ Chí Minh',
       demo.campus, demo.sort_order, '9:16', true, timestamptz '2026-12-09 00:00:00+00'
from demo
where not exists (select 1 from replaced where youtube_video_id = demo.video_id)
on conflict (youtube_video_id) do update set
  title = excluded.title, description = excluded.description, author_name = excluded.author_name,
  campus = excluded.campus, sort_order = excluded.sort_order, aspect_ratio = excluded.aspect_ratio,
  direct_video_url = null, is_published = excluded.is_published;

commit;
