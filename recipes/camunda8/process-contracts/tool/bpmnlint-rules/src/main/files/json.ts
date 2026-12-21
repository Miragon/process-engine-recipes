/**
 * Typed JSON values: the boundary between parsed documents (forms, element templates) and the analysis.
 * JSON.parse yields "any"; every read below goes through these guards so that the rest of the code stays typed.
 */
export type JsonPrimitive = string | number | boolean | null;
export type JsonValue = JsonPrimitive | JsonValue[] | { [key: string]: JsonValue };
export type JsonObject = { [key: string]: JsonValue };

// The one untyped read: JSON.parse returns any, which is exactly the shape JsonValue describes. Binding the
// function to the typed signature keeps the any out of every caller.
const parseUntyped: (text: string) => JsonValue = JSON.parse;

export function parseJson(text: string): JsonValue {
  return parseUntyped(text);
}

export function isJsonObject(value: JsonValue | undefined): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function isJsonArray(value: JsonValue | undefined): value is JsonValue[] {
  return Array.isArray(value);
}

/** The value of the field, or undefined when the value is not an object or has no such field. */
export function field(value: JsonValue | undefined, key: string): JsonValue | undefined {
  return isJsonObject(value) ? value[key] : undefined;
}

export function stringField(value: JsonValue | undefined, key: string): string | undefined {
  const result = field(value, key);
  return typeof result === 'string' ? result : undefined;
}

export function objectField(value: JsonValue | undefined, key: string): JsonObject | undefined {
  const result = field(value, key);
  return isJsonObject(result) ? result : undefined;
}

/** The objects of an array field; other entries and other value types are ignored. */
export function objectsField(value: JsonValue | undefined, key: string): JsonObject[] {
  const result = field(value, key);
  return isJsonArray(result) ? result.filter(isJsonObject) : [];
}
