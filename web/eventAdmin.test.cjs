const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadEventAdmin() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventAdmin.ts"),
    "utf8"
  );
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(require, mod, mod.exports);
  return mod.exports;
}

const baseForm = {
  title: "Hội thảo khoa học",
  description: "Mô tả",
  location: "Hội trường A",
  campus: "CS1",
  startAt: "2026-12-04T09:00",
  endAt: "2026-12-04T11:00",
  maxParticipants: 120,
  bannerUrl: "https://x.test/a.webp",
  registrationDeadline: "",
};

test("getEventStatusActions chỉ trả chuyển trạng thái hợp lệ", () => {
  const { getEventStatusActions } = loadEventAdmin();
  assert.deepEqual(
    getEventStatusActions("DRAFT").map((a) => a.status),
    ["PUBLISHED", "CANCELLED"]
  );
  assert.deepEqual(
    getEventStatusActions("PUBLISHED").map((a) => a.status),
    ["HAPPENING", "CANCELLED"]
  );
  assert.deepEqual(
    getEventStatusActions("HAPPENING").map((a) => a.status),
    ["COMPLETED", "CANCELLED"]
  );
  assert.deepEqual(getEventStatusActions("COMPLETED"), []);
  assert.deepEqual(getEventStatusActions("CANCELLED"), []);
});

test("isEventEditable chặn sự kiện đã kết thúc hoặc đã hủy", () => {
  const { isEventEditable } = loadEventAdmin();
  assert.equal(isEventEditable("DRAFT"), true);
  assert.equal(isEventEditable("PUBLISHED"), true);
  assert.equal(isEventEditable("HAPPENING"), true);
  assert.equal(isEventEditable("COMPLETED"), false);
  assert.equal(isEventEditable("CANCELLED"), false);
});

test("validateEventForm chặn start_at quá khứ khi xuất bản", () => {
  const { validateEventForm } = loadEventAdmin();
  const now = new Date("2026-12-03T10:00:00+07:00");
  assert.equal(
    validateEventForm(
      { ...baseForm, startAt: "2026-12-02T09:00" },
      { requireFutureStart: true, now }
    ),
    "Thời gian bắt đầu phải ở tương lai để xuất bản sự kiện."
  );
  assert.equal(
    validateEventForm(
      { ...baseForm, startAt: "2026-12-02T09:00" },
      { requireFutureStart: false, now }
    ),
    null
  );
});

test("validateEventForm chặn xuất bản khi thiếu ảnh bìa", () => {
  const { validateEventForm } = loadEventAdmin();
  assert.equal(
    validateEventForm(
      { ...baseForm, bannerUrl: "  " },
      { requireFutureStart: false, requireBanner: true }
    ),
    "Vui lòng chọn ảnh bìa cho sự kiện trước khi xuất bản."
  );
  assert.equal(
    validateEventForm(
      { ...baseForm, bannerUrl: "" },
      { requireFutureStart: false, requireBanner: false }
    ),
    null
  );
});

test("validateEventForm kiểm tra tên, địa điểm và thứ tự thời gian", () => {
  const { validateEventForm } = loadEventAdmin();
  const opts = { requireFutureStart: false };
  assert.equal(
    validateEventForm({ ...baseForm, title: "  a  " }, opts),
    "Tên sự kiện phải có ít nhất 3 ký tự."
  );
  assert.equal(
    validateEventForm({ ...baseForm, location: "  " }, opts),
    "Vui lòng nhập địa điểm tổ chức."
  );
  assert.equal(
    validateEventForm(
      { ...baseForm, startAt: "2026-12-04T11:00", endAt: "2026-12-04T09:00" },
      opts
    ),
    "Thời gian kết thúc phải sau thời gian bắt đầu."
  );
  assert.equal(validateEventForm(baseForm, opts), null);
});

test("toCreateEventRpcArgs và toEditEventRpcArgs dùng đúng tham số p_*", () => {
  const { toCreateEventRpcArgs, toEditEventRpcArgs } = loadEventAdmin();
  const createArgs = toCreateEventRpcArgs({ ...baseForm, title: "  X  " });
  assert.deepEqual(Object.keys(createArgs).sort(), [
    "p_banner_url",
    "p_campus",
    "p_description",
    "p_end_at",
    "p_location",
    "p_max_participants",
    "p_registration_deadline",
    "p_start_at",
    "p_title",
  ]);
  assert.equal(createArgs.p_title, "X");
  assert.equal(createArgs.p_max_participants, 120);
  assert.equal(createArgs.p_start_at, new Date(baseForm.startAt).toISOString());
  assert.equal(createArgs.p_banner_url, "https://x.test/a.webp");

  const emptyBanner = toCreateEventRpcArgs({ ...baseForm, bannerUrl: "  " });
  assert.equal(emptyBanner.p_banner_url, null);

  const editArgs = toEditEventRpcArgs("event-uuid", baseForm);
  assert.equal(editArgs.p_event_id, "event-uuid");
  assert.equal(editArgs.p_banner_url, "https://x.test/a.webp");
});

test("describeEventAdminError dịch mã lỗi RPC và có fallback", () => {
  const { describeEventAdminError } = loadEventAdmin();
  assert.equal(
    describeEventAdminError("INVALID_EVENT_TRANSITION"),
    "Không thể chuyển trạng thái sự kiện theo hướng này."
  );
  assert.equal(
    describeEventAdminError({ code: "42501", message: "FORBIDDEN" }),
    "Bạn không có quyền thực hiện thao tác này."
  );
  assert.equal(
    describeEventAdminError("EVENT_ALREADY_STARTED"),
    "Sự kiện đã bắt đầu nên không thể xuất bản."
  );
  assert.equal(
    describeEventAdminError("EVENT_IMAGE_REQUIRED"),
    "Vui lòng thêm ảnh bìa trước khi xuất bản sự kiện."
  );
  assert.equal(
    describeEventAdminError("something unexpected"),
    "Đã xảy ra lỗi khi cập nhật sự kiện. Vui lòng thử lại."
  );
});

function makeRpcRecorder(handlers) {
  const calls = [];
  const rpc = async (fn, args) => {
    calls.push({ fn, args });
    const handler = handlers[fn];
    if (!handler) return { data: null, error: null };
    return handler(args, calls);
  };
  return { rpc, calls };
}

test("persistEvent: xuất bản lại sau lỗi phải ghi đè giá trị mới trước khi publish", async () => {
  const { persistEvent } = loadEventAdmin();
  let published = false;
  const { rpc, calls } = makeRpcRecorder({
    create_event: () => ({ data: "event-1", error: null }),
    edit_event: () => ({ data: null, error: null }),
    set_event_status: () =>
      published
        ? { data: null, error: null }
        : { data: null, error: "EVENT_ALREADY_STARTED" },
  });

  const first = await persistEvent(rpc, {
    mode: "create",
    eventId: null,
    values: { ...baseForm, title: "Tiêu đề cũ" },
    publish: true,
  });
  assert.equal(first.eventId, "event-1");
  assert.equal(first.error, "Sự kiện đã bắt đầu nên không thể xuất bản.");

  published = true;
  const second = await persistEvent(rpc, {
    mode: "create",
    eventId: first.eventId,
    values: { ...baseForm, title: "Tiêu đề đã sửa" },
    publish: true,
  });
  assert.equal(second.error, null);

  const editCall = calls.find((c) => c.fn === "edit_event");
  assert.ok(editCall, "lần thử lại phải gọi edit_event");
  assert.equal(editCall.args.p_event_id, "event-1");
  assert.equal(editCall.args.p_title, "Tiêu đề đã sửa");
  assert.equal(
    calls.filter((c) => c.fn === "create_event").length,
    1,
    "không được tạo bản nháp thứ hai"
  );
});

test("persistEvent: tạo nháp không gọi publish; edit chỉ gọi edit_event", async () => {
  const { persistEvent } = loadEventAdmin();
  const draft = makeRpcRecorder({ create_event: () => ({ data: "event-2", error: null }) });
  const draftResult = await persistEvent(draft.rpc, {
    mode: "create",
    eventId: null,
    values: baseForm,
    publish: false,
  });
  assert.equal(draftResult.eventId, "event-2");
  assert.equal(draftResult.error, null);
  assert.deepEqual(draft.calls.map((c) => c.fn), ["create_event"]);

  const edit = makeRpcRecorder({ edit_event: () => ({ data: null, error: null }) });
  const editResult = await persistEvent(edit.rpc, {
    mode: "edit",
    eventId: "event-3",
    values: baseForm,
    publish: false,
  });
  assert.equal(editResult.error, null);
  assert.deepEqual(edit.calls.map((c) => c.fn), ["edit_event"]);
});

test("persistEvent: lỗi tạo sự kiện trả eventId null và thông điệp đã dịch", async () => {
  const { persistEvent } = loadEventAdmin();
  const { rpc } = makeRpcRecorder({
    create_event: () => ({ data: null, error: { code: "42501", message: "FORBIDDEN" } }),
  });
  const result = await persistEvent(rpc, {
    mode: "create",
    eventId: null,
    values: baseForm,
    publish: true,
  });
  assert.equal(result.eventId, null);
  assert.equal(result.error, "Bạn không có quyền thực hiện thao tác này.");
});

test("hạn đăng ký phải trước giờ bắt đầu", () => {
  const { validateEventForm } = loadEventAdmin();
  assert.equal(
    validateEventForm(
      { ...baseForm, registrationDeadline: "2026-12-04T09:30" },
      { requireFutureStart: false }
    ),
    "Hạn đăng ký phải trước thời gian bắt đầu."
  );
  assert.equal(
    validateEventForm(
      { ...baseForm, registrationDeadline: "2026-12-04T08:30" },
      { requireFutureStart: false }
    ),
    null
  );
  assert.equal(
    validateEventForm(
      { ...baseForm, registrationDeadline: "không-phải-ngày" },
      { requireFutureStart: false }
    ),
    "Hạn đăng ký không hợp lệ."
  );
});

test("RPC tạo/sửa gửi hạn đăng ký null hoặc ISO", () => {
  const { toCreateEventRpcArgs } = loadEventAdmin();
  assert.equal(
    toCreateEventRpcArgs({ ...baseForm }).p_registration_deadline,
    null
  );
  assert.equal(
    toCreateEventRpcArgs({
      ...baseForm,
      registrationDeadline: "2026-12-03T08:30",
    }).p_registration_deadline,
    new Date("2026-12-03T08:30").toISOString()
  );
});

test("normalizeEventCampus chuẩn hóa các biến thể cơ sở UTH", () => {
  const { normalizeEventCampus } = loadEventAdmin();
  assert.equal(normalizeEventCampus("CS1"), "CS1");
  assert.equal(normalizeEventCampus("ca 1"), "CS1");
  assert.equal(normalizeEventCampus("Cơ sở 1"), "CS1");
  assert.equal(normalizeEventCampus("Cơ sở 1 (Bình Thạnh)"), "CS1");
  assert.equal(normalizeEventCampus("CS1_QUANG_TRUNG"), "CS1");
  assert.equal(normalizeEventCampus("cs2"), "CS2");
  assert.equal(normalizeEventCampus("2"), "CS2");
  assert.equal(normalizeEventCampus("cơ sở 3"), "CS3");
  assert.equal(normalizeEventCampus("3"), "CS3");
  assert.equal(normalizeEventCampus("CS 3"), "CS3");

  assert.equal(normalizeEventCampus(null), null);
  assert.equal(normalizeEventCampus(undefined), null);
  assert.equal(normalizeEventCampus(""), null);
  assert.equal(normalizeEventCampus("Online"), null);
  assert.equal(normalizeEventCampus("CS4"), null);
  assert.equal(normalizeEventCampus("12"), null);
});

test("resolveInitialEventCampus chỉ mặc định CS1 khi tạo mới và giữ nguyên giá trị khi sửa", () => {
  const { resolveInitialEventCampus } = loadEventAdmin();
  assert.equal(resolveInitialEventCampus("create", undefined), "CS1");
  assert.equal(resolveInitialEventCampus("create", null), "CS1");
  assert.equal(resolveInitialEventCampus("create", ""), "CS1");
  assert.equal(resolveInitialEventCampus("create", "Online"), "CS1");

  assert.equal(resolveInitialEventCampus("edit", "Online"), "Online");
  assert.equal(resolveInitialEventCampus("edit", "  Online  "), "Online");
  assert.equal(resolveInitialEventCampus("edit", "Ký túc xá"), "Ký túc xá");
  assert.equal(resolveInitialEventCampus("edit", "ca 1"), "ca 1");
  assert.equal(resolveInitialEventCampus("edit", "CS2"), "CS2");
  assert.equal(resolveInitialEventCampus("edit", null), "");
  assert.equal(resolveInitialEventCampus("edit", undefined), "");
  assert.equal(resolveInitialEventCampus("edit", ""), "");
});

function loadEventEditorModal() {
  const React = require("react");
  const { renderToStaticMarkup } = require("react-dom/server");
  const src = fs.readFileSync(
    path.join(__dirname, "src/components/events/EventEditorModal.tsx"),
    "utf8"
  );
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  const eventAdmin = loadEventAdmin();
  const dtSrc = fs.readFileSync(
    path.join(__dirname, "src/utils/eventDateTime.ts"),
    "utf8"
  );
  const dtMod = { exports: {} };
  new Function("require", "module", "exports", ts.transpileModule(dtSrc, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText)(require, dtMod, dtMod.exports);
  const eventDateTime = dtMod.exports;

  function mockRequire(id) {
    if (id === "react") return React;
    if (id === "next/image") {
      return {
        __esModule: true,
        default: ({ fill: _fill, unoptimized: _unoptimized, ...props }) =>
          React.createElement("img", props),
      };
    }
    if (id === "@refinedev/core") {
      return { useGetIdentity: () => ({ data: { id: "user-1" } }) };
    }
    if (id === "lucide-react") {
      return new Proxy({}, { get: () => () => null });
    }
    if (id === "@/utils/supabase-client") {
      return { supabaseBrowserClient: { rpc: async () => ({ data: null, error: null }) } };
    }
    if (id === "@/utils/eventImages") {
      return { uploadEventBanner: async () => "https://x.test/banner.webp" };
    }
    if (id === "@/utils/eventAdmin") return eventAdmin;
    if (id === "@/utils/eventDateTime") return eventDateTime;
    if (id === "@/components/events/EventDateTimeField") {
      return {
        EventDateTimeField: ({ id: fieldId, label, value }) =>
          React.createElement(
            "div",
            { "data-testid": fieldId },
            label,
            " ",
            eventDateTime.formatVnDateTime(value)
          ),
      };
    }
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return {
    EventEditorModal: mod.exports.EventEditorModal,
    renderToStaticMarkup,
    React,
    eventAdmin,
  };
}

test("EventEditorModal: sửa sự kiện cơ sở Online giữ nguyên p_campus=Online và không ghi đè CS1", async () => {
  const { EventEditorModal, renderToStaticMarkup, React, eventAdmin } =
    loadEventEditorModal();
  const onlineEvent = {
    id: "evt-online-1",
    title: "Workshop Trực Tuyến",
    description: "Nội dung",
    location: "Google Meet",
    campus: "Online",
    start_at: "2026-12-20T09:00:00.000Z",
    end_at: "2026-12-20T11:00:00.000Z",
    registration_deadline: null,
    max_participants: 100,
    status: "PUBLISHED",
    banner_url: "https://x.test/b.webp",
  };

  const editHtml = renderToStaticMarkup(
    React.createElement(EventEditorModal, {
      mode: "edit",
      event: onlineEvent,
      onClose: () => {},
      onSaved: () => {},
    })
  );
  assert.match(
    editHtml,
    /<option value="Online" selected="">Online \(giữ nguyên\)<\/option>/
  );

  const calls = [];
  const res = await eventAdmin.persistEvent(
    async (fn, args) => {
      calls.push({ fn, args });
      return { data: null, error: null };
    },
    {
      mode: "edit",
      eventId: onlineEvent.id,
      values: {
        title: onlineEvent.title,
        description: onlineEvent.description,
        location: onlineEvent.location,
        campus: eventAdmin.resolveInitialEventCampus("edit", onlineEvent.campus),
        startAt: "2026-12-20T16:00",
        endAt: "2026-12-20T18:00",
        maxParticipants: onlineEvent.max_participants,
        bannerUrl: onlineEvent.banner_url,
        registrationDeadline: "",
      },
      publish: false,
    }
  );
  assert.equal(res.error, null);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].fn, "edit_event");
  assert.equal(calls[0].args.p_campus, "Online");

  const createHtml = renderToStaticMarkup(
    React.createElement(EventEditorModal, {
      mode: "create",
      onClose: () => {},
      onSaved: () => {},
    })
  );
  assert.match(createHtml, /<option value="CS1" selected="">/);
  assert.doesNotMatch(createHtml, /\(giữ nguyên\)/);
});
