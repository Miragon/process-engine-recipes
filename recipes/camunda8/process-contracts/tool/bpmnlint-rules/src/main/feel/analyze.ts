/**
 * FEEL analysis on the lezer-feel syntax tree (the parser the Camunda Modeler and camunda-compat use as well).
 *
 * Yields per expression the free variables (root names) and the full access paths from those roots (a.b.c with
 * "[]" for filters and "[n]" for index access). Local bindings are excluded: context keys (later entries see
 * earlier ones), iteration variables of for/some/every, formal parameters of function definitions and function
 * names.
 *
 * Known limit: names inside a filter ("list[name = x]") are not reported. FEEL resolves them against the list
 * element first; whether "name" or "x" is a field of the element or a process variable cannot be decided statically.
 */
import { parser } from '@bpmn-io/lezer-feel';

// Derive the node type from the parser instead of importing @lezer/common: under nodenext (CommonJS build)
// TypeScript would otherwise see two copies of the type.
type SyntaxNode = ReturnType<typeof parser.parse>['topNode'];

/** An access path from a free variable, e.g. response.body.items[].name. */
export interface FeelPath {
  root: string;
  /** Member names; LIST_STEP "[]" stands for a filter (result stays a list), INDEX_STEP "[n]" for an index access. */
  steps: string[];
}

export interface FeelAnalysis {
  variables: Set<string>;
  paths: FeelPath[];
}

export const LIST_STEP = '[]';
export const INDEX_STEP = '[n]';

/** Strip the leading "=" and trim. */
export function stripFeelPrefix(expression: string | undefined): string {
  const trimmed = (expression ?? '').trim();
  return trimmed.startsWith('=') ? trimmed.slice(1).trim() : trimmed;
}

/** Is the value a FEEL expression (with "=" prefix) rather than static text? */
export function isFeelExpression(value: string | undefined): boolean {
  return (value ?? '').trim().startsWith('=');
}

/** A numeric index such as [1] or [-1] (as opposed to a filter such as [x > 1]). */
function isNumericIndex(node: SyntaxNode): boolean {
  if (node.name === 'NumericLiteral') {
    return true;
  }
  if (node.name === 'ArithmeticExpression') {
    const parts = children(node);
    return parts.length === 2 && parts[0]?.name === 'ArithOp' && parts[1]?.name === 'NumericLiteral';
  }
  return false;
}

function children(node: SyntaxNode): SyntaxNode[] {
  const result: SyntaxNode[] = [];
  for (let child = node.firstChild; child; child = child.nextSibling) {
    result.push(child);
  }
  return result;
}

class Analyzer {
  readonly variables = new Set<string>();
  readonly paths: FeelPath[] = [];
  private readonly scopes: Set<string>[] = [];

  constructor(private readonly source: string) {}

  private text(node: SyntaxNode): string {
    return this.source.slice(node.from, node.to).replace(/\s+/g, ' ').trim();
  }

  private isLocal(name: string): boolean {
    return this.scopes.some((scope) => scope.has(name));
  }

  private withScope<T>(names: Iterable<string>, body: (scope: Set<string>) => T): T {
    const scope = new Set(names);
    this.scopes.push(scope);
    try {
      return body(scope);
    } finally {
      this.scopes.pop();
    }
  }

  /** Register a free variable at the root of an access. */
  private root(name: string, steps: string[], inFilter: boolean): FeelPath | undefined {
    if (inFilter || this.isLocal(name)) {
      return undefined;
    }
    this.variables.add(name);
    const path = { root: name, steps };
    this.paths.push(path);
    return path;
  }

  /**
   * Resolve an access chain: returns the path when the expression is a (possibly filtered) path chain from a free
   * variable; every other sub expression is visited normally.
   */
  private resolve(node: SyntaxNode, inFilter: boolean): FeelPath | undefined {
    switch (node.name) {
      case 'VariableName':
        return this.root(this.text(node), [], inFilter);
      case 'ParenthesizedExpression':
        return this.resolveParenthesized(node, inFilter);
      case 'PathExpression':
        return this.resolvePath(node, inFilter);
      case 'FilterExpression':
        return this.resolveFilter(node, inFilter);
      default:
        this.visit(node, inFilter);
        return undefined;
    }
  }

  private resolveParenthesized(node: SyntaxNode, inFilter: boolean): FeelPath | undefined {
    const inner = children(node).filter((child) => child.name !== '(' && child.name !== ')');
    return inner.length === 1 && inner[0] ? this.resolve(inner[0], inFilter) : this.visitChildren(node, inFilter);
  }

  /** a.b.c: the members extend the path of the base. */
  private resolvePath(node: SyntaxNode, inFilter: boolean): FeelPath | undefined {
    const [base, ...rest] = children(node);
    if (!base) {
      return undefined;
    }
    const path = this.resolve(base, inFilter);
    const members = rest.filter((child) => child.name === 'PathName').map((child) => this.text(child));
    path?.steps.push(...members);
    return path;
  }

  /** a[...]: an index keeps one element, a filter keeps a list; names inside the filter are ambiguous. */
  private resolveFilter(node: SyntaxNode, inFilter: boolean): FeelPath | undefined {
    const [base, ...rest] = children(node);
    if (!base) {
      return undefined;
    }
    const path = this.resolve(base, inFilter);
    const body = rest.filter((child) => child.name !== '[' && child.name !== ']');
    if (path) {
      path.steps.push(body.length === 1 && body[0] && isNumericIndex(body[0]) ? INDEX_STEP : LIST_STEP);
    }
    // Filter body: names are ambiguous (list element or environment), visited only for completeness.
    for (const child of body) {
      this.visit(child, true);
    }
    return path;
  }

  private visitChildren(node: SyntaxNode, inFilter: boolean): undefined {
    for (const child of children(node)) {
      this.visit(child, inFilter);
    }
    return undefined;
  }

  /** Node kinds with their own scoping or naming rules; everything else is visited structurally. */
  private readonly handlers: Record<string, (node: SyntaxNode, inFilter: boolean) => void> = {
    VariableName: (node, inFilter) => void this.resolve(node, inFilter),
    PathExpression: (node, inFilter) => void this.resolve(node, inFilter),
    FilterExpression: (node, inFilter) => void this.resolve(node, inFilter),
    ParenthesizedExpression: (node, inFilter) => void this.resolve(node, inFilter),
    FunctionInvocation: (node, inFilter) => this.visitFunctionInvocation(node, inFilter),
    NamedParameter: (node, inFilter) => this.visitNamedParameter(node, inFilter),
    Context: (node, inFilter) => this.visitContext(node, inFilter),
    ForExpression: (node, inFilter) => this.visitIteration(node, inFilter),
    QuantifiedExpression: (node, inFilter) => this.visitIteration(node, inFilter),
    FunctionDefinition: (node, inFilter) => this.visitFunctionDefinition(node, inFilter)
  };

  visit(node: SyntaxNode, inFilter: boolean): void {
    const handler = this.handlers[node.name];
    if (handler) {
      handler(node, inFilter);
    } else {
      this.visitChildren(node, inFilter);
    }
  }

  /** The first child is the function name (VariableName) or an expression yielding a function. */
  private visitFunctionInvocation(node: SyntaxNode, inFilter: boolean): void {
    const [callee, ...rest] = children(node);
    if (callee && callee.name !== 'VariableName') {
      this.visit(callee, inFilter);
    }
    for (const child of rest) {
      this.visit(child, inFilter);
    }
  }

  /** The parameter name of "f(a: x)" is not a variable. */
  private visitNamedParameter(node: SyntaxNode, inFilter: boolean): void {
    for (const child of children(node)) {
      if (child.name !== 'ParameterName') {
        this.visit(child, inFilter);
      }
    }
  }

  /** Context entries see the keys of the earlier entries. */
  private visitContext(node: SyntaxNode, inFilter: boolean): void {
    this.withScope([], (scope) => {
      for (const entry of children(node)) {
        if (entry.name !== 'ContextEntry') {
          continue;
        }
        for (const part of children(entry)) {
          if (part.name !== 'Key') {
            this.visit(part, inFilter);
          }
        }
        const key = entry.getChild('Key')?.getChild('Name');
        if (key) {
          scope.add(this.text(key));
        }
      }
    });
  }

  /** for/some/every: the iteration contexts are visited, the iteration variables are local to the body. */
  private visitIteration(node: SyntaxNode, inFilter: boolean): void {
    this.withScope([], (scope) => {
      for (const part of children(node)) {
        if (part.name === 'InExpressions') {
          this.visitInExpressions(part, scope, inFilter);
        } else {
          this.visit(part, inFilter);
        }
      }
    });
  }

  private visitInExpressions(inExpressions: SyntaxNode, scope: Set<string>, inFilter: boolean): void {
    for (const inExpression of children(inExpressions)) {
      for (const piece of children(inExpression)) {
        if (piece.name === 'IterationContext') {
          this.visit(piece, inFilter);
        }
      }
      const name = inExpression.getChild('Name');
      if (name) {
        scope.add(this.text(name));
      }
    }
  }

  /** The formal parameters are local to the function body. */
  private visitFunctionDefinition(node: SyntaxNode, inFilter: boolean): void {
    const parameters = children(node.getChild('FormalParameters') ?? node)
      .map((parameter) => parameter.getChild('ParameterName')?.getChild('Name'))
      .filter((name): name is SyntaxNode => name !== null && name !== undefined)
      .map((name) => this.text(name));
    this.withScope(parameters, () => {
      const body = node.getChild('FunctionBody');
      if (body) {
        this.visit(body, inFilter);
      }
    });
  }
}

/** Free variables and access paths of a FEEL expression ("=" prefix optional). */
export function analyzeFeel(expression: string | undefined): FeelAnalysis {
  const source = stripFeelPrefix(expression);
  const analyzer = new Analyzer(source);
  if (source !== '') {
    analyzer.visit(parser.parse(source).topNode, false);
  }
  return { variables: analyzer.variables, paths: analyzer.paths };
}

/** Root names of all free variables. */
export function freeVariables(expression: string | undefined): Set<string> {
  return analyzeFeel(expression).variables;
}

/** Is the expression a plain variable access "=name" (identity)? Returns the name or undefined. */
export function identityVariable(expression: string | undefined): string | undefined {
  const source = stripFeelPrefix(expression);
  return /^[A-Za-z_][\w]*$/.test(source) ? source : undefined;
}

/** Top-level keys of a FEEL context literal "={ a: ..., b: ... }". */
export function contextKeys(expression: string | undefined): string[] {
  const source = stripFeelPrefix(expression);
  if (source === '') {
    return [];
  }
  const context = parser.parse(source).topNode.getChild('Context');
  if (!context) {
    return [];
  }
  const keys: string[] = [];
  for (const entry of children(context)) {
    const name = entry.name === 'ContextEntry' ? entry.getChild('Key')?.getChild('Name') : null;
    if (name) {
      keys.push(source.slice(name.from, name.to).replace(/^`|`$/g, '').trim());
    }
  }
  return keys;
}
