// This is a review hint, not proof that a contact is reachable.
export function needsContactReview(contact: string): boolean {
  const value = contact.trim();
  if (/^https:\/\/zalo\.me\/\S+$/i.test(value)) return false;
  return !/^(?:0\d{9}|\+84\d{9})$/.test(value.replace(/[\s.()-]/g, ""));
}
