/**
 * bpmnlint hands the rules moddle elements parsed with the Zeebe moddle (see moddleExtensions in .bpmnlintrc; the
 * modeler parses the same way). Moddle elements are dynamic; these types describe them loosely enough that the
 * accessors in model/moddle.ts can narrow every dynamic read once, so the rules stay fully typed without
 * any/unknown/casts.
 */

/** Scalar attribute values of a moddle element (type, key, value, isExecutable, ...). */
export type ModdleAttributeValue = string | number | boolean | null | undefined;

/** Any value reachable through a property of a moddle element. */
export type ModdleProperty =
  ModdleAttributeValue | ModdleElement | ModdleElement[] | ((this: ModdleElement, type: string) => boolean);

/** Loosely typed moddle element: known structural fields are named, everything else goes through the index signature. */
export interface ModdleElement {
  $type: string;
  $parent?: ModdleElement;
  $instanceOf?: (this: ModdleElement, type: string) => boolean;
  id?: string;
  name?: string;
  extensionElements?: ModdleElement;
  [property: string]: ModdleProperty;
}
