/**
 * The REST connector as the rules see it: how a REST task is recognized, the task headers the element templates
 * write, and the implicit contexts the connector runtime hands to the FEEL expressions.
 */
import { extension, getString, is, Type } from './moddle';
import type { ModdleElement } from '../types';

// Task definition types of the REST/HTTP connectors. The separator is part of the match (http-json:, rest:,
// connector-http-) so that related types such as io.camunda:restXYZ:1 do not match.
const REST_TASK_TYPE = /^io\.camunda:(http-json:|rest:|connector-http-)/;

/** Task headers of the REST connector template. */
export const Header = {
  ResultVariable: 'resultVariable',
  ResultExpression: 'resultExpression',
  ErrorExpression: 'errorExpression'
} as const;

/** Root names of the contexts the connector runtime binds while evaluating the expressions. */
export const ContextRoot = {
  Response: 'response',
  Error: 'error',
  Request: 'request'
} as const;

/** Implicit variables visible in the headers and properties of a connector task. */
export const CONNECTOR_LOCALS: readonly string[] = [ContextRoot.Response, ContextRoot.Error, ContextRoot.Request];

/** Fields of the response context (resultExpression) and of the error context (errorExpression). */
export const RESPONSE_FIELDS: readonly string[] = ['status', 'headers', 'body', 'document'];
export const ERROR_FIELDS: readonly string[] = ['code', 'message', 'type', 'variables'];
export const BODY_FIELD = 'body';
export const VARIABLES_FIELD = 'variables';

export function isRestTask(node: ModdleElement): boolean {
  if (!is(node, Type.ServiceTask)) {
    return false;
  }
  const taskType = getString(extension(node, Type.TaskDefinition), 'type') ?? '';
  return REST_TASK_TYPE.test(taskType);
}
