export const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

export interface FocusableElement {
  focus: () => void;
  disabled?: boolean;
  hidden?: boolean;
  getAttribute?: (name: string) => string | null;
}

export interface FocusContainer {
  querySelectorAll: (selector: string) => Iterable<unknown>;
  focus?: () => void;
}

function isFocusableElement(node: unknown): node is FocusableElement {
  if (!node || typeof node !== "object") return false;
  const candidate = node as FocusableElement;
  if (typeof candidate.focus !== "function") return false;
  if (candidate.disabled === true || candidate.hidden === true) return false;
  if (
    typeof candidate.getAttribute === "function" &&
    candidate.getAttribute("aria-hidden") === "true"
  ) {
    return false;
  }
  return true;
}

export function getFocusableElements(
  container: FocusContainer | null | undefined
): FocusableElement[] {
  if (!container || typeof container.querySelectorAll !== "function") {
    return [];
  }
  const elements: FocusableElement[] = [];
  for (const node of container.querySelectorAll(FOCUSABLE_SELECTOR)) {
    if (isFocusableElement(node)) {
      elements.push(node);
    }
  }
  return elements;
}

export function focusInitialModalElement(
  container: FocusContainer | null | undefined,
  preferredElement?: FocusableElement | null
): FocusableElement | null {
  if (isFocusableElement(preferredElement)) {
    preferredElement.focus();
    return preferredElement;
  }
  const focusables = getFocusableElements(container);
  if (focusables.length > 0) {
    focusables[0].focus();
    return focusables[0];
  }
  if (container && typeof container.focus === "function") {
    container.focus();
  }
  return null;
}

export function trapModalFocusKeyDown(
  event: { key: string; shiftKey?: boolean; preventDefault: () => void },
  container: FocusContainer | null | undefined,
  activeElement: unknown,
  onEscape: () => void
): boolean {
  if (event.key === "Escape") {
    event.preventDefault();
    onEscape();
    return true;
  }
  if (event.key !== "Tab") {
    return false;
  }

  const focusables = getFocusableElements(container);
  if (focusables.length === 0) {
    event.preventDefault();
    return true;
  }

  const first = focusables[0];
  const last = focusables[focusables.length - 1];
  const currentIndex = focusables.indexOf(activeElement as FocusableElement);

  if (event.shiftKey) {
    if (currentIndex <= 0) {
      event.preventDefault();
      last.focus();
      return true;
    }
    return false;
  }

  if (currentIndex === -1 || currentIndex === focusables.length - 1) {
    event.preventDefault();
    first.focus();
    return true;
  }

  return false;
}

export function restoreFocus(triggerElement?: FocusableElement | null): void {
  if (triggerElement && typeof triggerElement.focus === "function") {
    triggerElement.focus();
  }
}
