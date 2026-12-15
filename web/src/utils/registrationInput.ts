interface RegistrationInput {
  email?: string | null;
  password?: string | null;
  name?: string | null;
  studentId?: string | null;
  faculty?: string | null;
  major?: string | null;
  className?: string | null;
  phoneNumber?: string | null;
}

export function isRegistrationInput(value: unknown): value is RegistrationInput {
  if (value === null || typeof value !== "object" || Array.isArray(value)) return false;
  return ["email", "password", "name", "studentId", "faculty", "major", "className", "phoneNumber"].every(key => {
    const field: unknown = Reflect.get(value, key);
    return field == null || typeof field === "string";
  });
}
