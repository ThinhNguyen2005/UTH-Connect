export type AdminBriefingScope = "operations" | "monitoring" | "reports";

export type AdminBriefingPriority = "high" | "medium" | "low";

export const ALLOWED_ACTION_TARGETS = {
  users_pending: {
    href: "/admin/users?verification=PENDING",
    defaultLabel: "Duyệt xác thực MSSV",
  },
  users_all: {
    href: "/admin/users",
    defaultLabel: "Quản lý tài khoản",
  },
  moderation_pending: {
    href: "/admin/moderation?tab=pending",
    defaultLabel: "Duyệt tin trọ chờ duyệt",
  },
  moderation_reported: {
    href: "/admin/moderation?tab=reported",
    defaultLabel: "Xem tin trọ bị báo cáo",
  },
  incidents_open: {
    href: "/admin/incidents?status=OPEN",
    defaultLabel: "Xử lý sự cố đang mở",
  },
  events: {
    href: "/admin/events",
    defaultLabel: "Quản lý sự kiện",
  },
  books: {
    href: "/admin/books",
    defaultLabel: "Kiểm duyệt sách",
  },
  monitoring: {
    href: "/admin/monitoring",
    defaultLabel: "Xem giám sát hệ thống",
  },
  reports: {
    href: "/admin/reports",
    defaultLabel: "Mở trang xuất báo cáo",
  },
} as const;

export type AdminBriefingTargetKey = keyof typeof ALLOWED_ACTION_TARGETS;

export interface AdminBriefingAction {
  priority: AdminBriefingPriority;
  title: string;
  reason: string;
  targetKey: AdminBriefingTargetKey;
  href: string;
  actionLabel: string;
}

export interface AdminBriefingResult {
  scope: AdminBriefingScope;
  model: string;
  headline: string;
  summary: string;
  highlights: string[];
  nextActions: AdminBriefingAction[];
  inputTokens: number | null;
  outputTokens: number | null;
  generatedAt: string;
  cached: boolean;
  stale?: boolean;
}

const VALID_SCOPES = new Set<string>(["operations", "monitoring", "reports"]);
const VALID_PRIORITIES = new Set<string>(["high", "medium", "low"]);
const PRIORITY_RANK: Readonly<Record<AdminBriefingPriority, number>> = {
  high: 0,
  medium: 1,
  low: 2,
};

export function isValidBriefingScope(value: unknown): value is AdminBriefingScope {
  return typeof value === "string" && VALID_SCOPES.has(value);
}

function capString(value: unknown, maxLength: number): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  if (!trimmed) return null;
  return trimmed.length <= maxLength ? trimmed : `${trimmed.slice(0, maxLength)}...`;
}

export function parseAdminBriefingJson(
  rawText: string | null | undefined,
  meta: {
    scope: AdminBriefingScope;
    model: string;
    inputTokens: number | null;
    outputTokens: number | null;
    now?: Date;
  },
): AdminBriefingResult | null {
  if (typeof rawText !== "string" || !rawText.trim()) return null;
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    return null;
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return null;

  const obj = parsed as Record<string, unknown>;
  const headline = capString(obj.headline, 160);
  const summary = capString(obj.summary, 500);
  if (!headline || !summary) return null;

  const highlights: string[] = [];
  if (Array.isArray(obj.highlights)) {
    for (const item of obj.highlights) {
      const point = capString(item, 180);
      if (point && !highlights.includes(point)) {
        highlights.push(point);
      }
      if (highlights.length >= 3) break;
    }
  }

  const nextActions: AdminBriefingAction[] = [];
  const seenTargets = new Set<AdminBriefingTargetKey>();
  if (Array.isArray(obj.next_actions)) {
    for (const item of obj.next_actions) {
      if (!item || typeof item !== "object" || Array.isArray(item)) continue;
      const action = item as Record<string, unknown>;
      const targetKey = action.target_key;
      if (
        typeof targetKey !== "string" ||
        !Object.hasOwn(ALLOWED_ACTION_TARGETS, targetKey)
      ) {
        continue;
      }
      const typedTarget = targetKey as AdminBriefingTargetKey;
      if (seenTargets.has(typedTarget)) continue;
      const priority =
        typeof action.priority === "string" && VALID_PRIORITIES.has(action.priority)
          ? (action.priority as AdminBriefingPriority)
          : "medium";
      const title = capString(action.title, 120);
      const reason = capString(action.reason, 220);
      if (!title || !reason) continue;

      const targetMeta = ALLOWED_ACTION_TARGETS[typedTarget];
      seenTargets.add(typedTarget);
      nextActions.push({
        priority,
        title,
        reason,
        targetKey: typedTarget,
        href: targetMeta.href,
        actionLabel: targetMeta.defaultLabel,
      });
      if (nextActions.length >= 3) break;
    }
  }

  nextActions.sort((a, b) => PRIORITY_RANK[a.priority] - PRIORITY_RANK[b.priority]);

  return {
    scope: meta.scope,
    model: meta.model,
    headline,
    summary,
    highlights,
    nextActions,
    inputTokens: meta.inputTokens,
    outputTokens: meta.outputTokens,
    generatedAt: (meta.now ?? new Date()).toISOString(),
    cached: false,
  };
}
