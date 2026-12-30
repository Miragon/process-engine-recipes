/**
 * The response contract of a REST element template (x-response-schema, written by
 * tool/openapi-template-generator from the OpenAPI spec of a vendor): per side the distinct response schemas of the
 * operation, fully resolved (no $ref, no allOf), in the JSON Schema subset type/properties/items.
 *
 * checkPath checks a FEEL access path (body.items[].id) against one schema: objects through properties, lists
 * through items (a field access on a list is a projection in FEEL), objects without properties are free-form and
 * allow everything below them.
 */
import { INDEX_STEP, LIST_STEP } from '../feel/analyze';
import { field, isJsonArray, isJsonObject, objectField, stringField, type JsonValue } from '../files/json';

export interface ResponseSchema {
  type?: string;
  properties?: Record<string, ResponseSchema>;
  items?: ResponseSchema;
}

export interface ResponseContract {
  /** Schemas of the 2xx responses (empty: the operation documents no response body). */
  success: ResponseSchema[];
  /** Schemas of the other responses (empty: the error body is undocumented and not checked). */
  error: ResponseSchema[];
}

export type PathCheck = { ok: true } | { ok: false; at: string; reason: string; known: string[] };

export const RESPONSE_SCHEMA_KEY = 'x-response-schema';

const Side = { Success: 'success', Error: 'error' } as const;
const PRIMITIVE_TYPES = new Set(['string', 'number', 'integer', 'boolean']);

/** The parts of a schema the path check uses; other JSON Schema keywords are ignored. */
function parseSchema(value: JsonValue | undefined): ResponseSchema {
  const schema: ResponseSchema = {};
  const type = stringField(value, 'type');
  if (type !== undefined) {
    schema.type = type;
  }
  const properties = objectField(value, 'properties');
  if (properties) {
    schema.properties = Object.fromEntries(
      Object.entries(properties).map(([name, property]) => [name, parseSchema(property)])
    );
  }
  const items = field(value, 'items');
  if (isJsonObject(items)) {
    schema.items = parseSchema(items);
  }
  return schema;
}

function parseSide(contract: JsonValue, side: string): ResponseSchema[] {
  const schemas = field(contract, side);
  if (!isJsonArray(schemas)) {
    throw new Error(`${RESPONSE_SCHEMA_KEY}.${side} is not a list`);
  }
  return schemas.map(parseSchema);
}

/** The contract of a template document; undefined when the template carries none, throws when it is malformed. */
export function parseContract(template: JsonValue): ResponseContract | undefined {
  const contract = field(template, RESPONSE_SCHEMA_KEY);
  if (contract === undefined) {
    return undefined;
  }
  if (!isJsonObject(contract)) {
    throw new Error(`${RESPONSE_SCHEMA_KEY} is not an object`);
  }
  return { success: parseSide(contract, Side.Success), error: parseSide(contract, Side.Error) };
}

function isFreeForm(schema: ResponseSchema): boolean {
  const isPrimitive = schema.type !== undefined && PRIMITIVE_TYPES.has(schema.type);
  return !isPrimitive && !schema.properties && !schema.items;
}

/**
 * Checks an access path (steps after "body") against a schema. Tracks whether the current value is a list: a
 * filter yields a list again, an index one element, a field access on a list projects onto the elements and stays
 * a list (FEEL semantics).
 */
export function checkPath(schema: ResponseSchema, steps: string[]): PathCheck {
  const walk = new PathWalk(schema);
  for (const step of steps) {
    const failure = step === LIST_STEP || step === INDEX_STEP ? walk.enterList(step) : walk.enterField(step);
    if (failure) {
      return failure;
    }
  }
  return { ok: true };
}

/** The state of one path check: the current schema, whether it is a list, and the steps walked so far. */
class PathWalk {
  private current: ResponseSchema;
  private list = false;
  private readonly walked: string[] = [];

  constructor(start: ResponseSchema) {
    this.current = start;
  }

  private location(): string {
    return this.walked.length === 0 ? 'body' : `body${this.walked.join('')}`;
  }

  private descendIntoItems(): boolean {
    if (this.current.items) {
      this.current = this.current.items;
      return true;
    }
    return false;
  }

  enterList(step: string): PathCheck | undefined {
    if (this.descendIntoItems() || this.list) {
      this.list = step === LIST_STEP;
    } else if (!isFreeForm(this.current)) {
      return {
        ok: false,
        at: this.location(),
        reason: 'is not a list',
        known: Object.keys(this.current.properties ?? {})
      };
    }
    this.walked.push(step);
    return undefined;
  }

  enterField(step: string): PathCheck | undefined {
    if (this.current.items && !this.current.properties) {
      this.descendIntoItems();
      this.list = true;
    }
    if (this.current.properties) {
      const next = this.current.properties[step];
      if (!next) {
        return {
          ok: false,
          at: this.location(),
          reason: `has no field "${step}"`,
          known: Object.keys(this.current.properties)
        };
      }
      this.current = next;
    } else if (!isFreeForm(this.current)) {
      return {
        ok: false,
        at: this.location(),
        reason: `is a ${this.current.type ?? 'value'} and has no field "${step}"`,
        known: []
      };
    }
    this.walked.push(`.${step}`);
    return undefined;
  }
}
