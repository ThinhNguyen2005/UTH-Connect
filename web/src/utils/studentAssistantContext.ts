const MAX_CONTEXT_AGE_MS = 5 * 60 * 1000;
const MAX_CONTEXT_LENGTH = 3072;

/** Local in-memory receipt only. The server authenticates and enforces the
 * signed expiration; the browser wall clock is not a trusted time source. */
export class StudentAssistantContextReceipt {
  private token?: string;
  private receivedAt = 0;
  private expired = false;

  constructor(private readonly elapsedMillis: () => number = () => performance.now()) {}

  receive(value: unknown): string | undefined {
    if (!this.structurallyValid(value)) {
      this.clear();
      return undefined;
    }
    // A repeated token is not a new issuance, even after local expiration.
    if (value !== this.token) {
      this.token = value;
      this.receivedAt = this.elapsedMillis();
      this.expired = false;
    }
    return this.activeToken();
  }

  activeToken(): string | undefined {
    return this.remainingMillis() > 0 ? this.token : undefined;
  }

  remainingMillis(): number {
    if (!this.token || this.expired) return 0;
    const age = this.elapsedMillis() - this.receivedAt;
    if (!Number.isFinite(age) || age < 0 || age >= MAX_CONTEXT_AGE_MS) {
      this.expired = true;
      return 0;
    }
    return MAX_CONTEXT_AGE_MS - age;
  }

  clear(): void {
    this.token = undefined;
    this.receivedAt = 0;
    this.expired = false;
  }

  private structurallyValid(value: unknown): value is string {
    if (typeof value !== "string" || value.length === 0 || value.length > MAX_CONTEXT_LENGTH) return false;
    const parts = value.split(".");
    if (parts.length !== 4 || !["v1", "v2"].includes(parts[0])) return false;
    return /^[0-9]+$/.test(parts[1]) && Number.isSafeInteger(Number(parts[1])) && Number(parts[1]) > 0 &&
      /^[A-Za-z0-9_-]+$/.test(parts[2]) && /^[A-Za-z0-9_-]+$/.test(parts[3]);
  }
}
