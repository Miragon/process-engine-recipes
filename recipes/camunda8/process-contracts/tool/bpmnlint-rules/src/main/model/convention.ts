/**
 * The signature convention, stated once for both readers of it: the moddle of the linted file (signature.ts) and
 * the XML scanner over the other files of the repository (registry.ts).
 *
 *   - Inputs:  output mappings of the top-level start events with identity (source "=name", target "name");
 *              an empty ioMapping means "no inputs".
 *   - Outputs: targets of the output mappings at the top-level none end events; error and terminate end events
 *              deliver no result to the caller and do not count.
 */
import { Type, type ModdleType } from './moddle';

/** Event definitions with which an end event delivers no result to the caller. */
export const NON_RESULT_END_EVENT_DEFINITIONS: readonly ModdleType[] = [
  Type.ErrorEventDefinition,
  Type.TerminateEventDefinition
];

/** Local XML tag name of a moddle type as the scanner reports it: "bpmn:ErrorEventDefinition" -> "erroreventdefinition". */
export function xmlLocalName(type: ModdleType): string {
  const colon = type.indexOf(':');
  return (colon >= 0 ? type.slice(colon + 1) : type).toLowerCase();
}
