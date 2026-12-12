export type AdminUsersVerificationFilter = "ALL" | "PENDING";
export type HousingModerationTab = "all" | "pending" | "open" | "reported";

function getSingleParameter(search: string, name: string): string | null {
  const values = new URLSearchParams(search).getAll(name);
  return values.length === 1 ? values[0] : null;
}

export function parseAdminUsersVerificationFilter(search: string): AdminUsersVerificationFilter {
  return getSingleParameter(search, "verification") === "PENDING" ? "PENDING" : "ALL";
}

export function parseHousingModerationTab(search: string): HousingModerationTab {
  const tab = getSingleParameter(search, "tab");
  return tab === "pending" || tab === "open" || tab === "reported" || tab === "all"
    ? tab
    : "pending";
}
