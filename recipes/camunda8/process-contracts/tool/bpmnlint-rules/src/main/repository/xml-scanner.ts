/**
 * Minimal synchronous XML tag scanner for the process registry.
 *
 * bpmnlint rules run synchronously and only see the file being linted. To compare a caller with its callee the
 * other BPMN files of the repository must be read: without bpmn-moddle (asynchronous) and without saxen
 * (ESM only). The modeler serializer always writes "<", ">" and "&" in attribute values as entities, so a scanner
 * over tags and attributes is enough; comments, CDATA and the prolog are skipped.
 */

/** An opened tag with its local name (without namespace prefix) and attributes. */
export interface XmlTag {
  /** Local name, lower case, e.g. "startevent" for <bpmn:startEvent>. */
  localName: string;
  /** Attributes by their name including prefix (e.g. "zeebe:modelerTemplate"). */
  attrs: Record<string, string>;
  selfClosing: boolean;
}

export interface XmlVisitor {
  openTag?(tag: XmlTag, depth: number): void;
  closeTag?(localName: string, depth: number): void;
}

const ENTITIES: Record<string, string> = {
  amp: '&',
  lt: '<',
  gt: '>',
  quot: '"',
  apos: "'"
};

/** Decode XML entities (named, decimal, hexadecimal). */
function decodeEntities(value: string): string {
  return value.replace(/&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);/g, (match, entity: string) => {
    if (entity.startsWith('#x')) {
      return String.fromCodePoint(parseInt(entity.slice(2), 16));
    }
    if (entity.startsWith('#')) {
      return String.fromCodePoint(parseInt(entity.slice(1), 10));
    }
    return ENTITIES[entity] ?? match;
  });
}

function localNameOf(qualifiedName: string): string {
  const colon = qualifiedName.lastIndexOf(':');
  return (colon >= 0 ? qualifiedName.slice(colon + 1) : qualifiedName).toLowerCase();
}

const ATTR_PATTERN = /([^\s=]+)\s*=\s*(?:"([^"]*)"|'([^']*)')/g;

function parseAttrs(raw: string): Record<string, string> {
  const attrs: Record<string, string> = {};
  for (const match of raw.matchAll(ATTR_PATTERN)) {
    const name = match[1];
    const value = match[2] ?? match[3] ?? '';
    if (name) {
      attrs[name] = decodeEntities(value);
    }
  }
  return attrs;
}

/** Markup that is skipped without visiting: its opening sequence and the sequence that ends it. */
const SKIPPED_MARKUP: ReadonlyArray<{ open: string; close: string }> = [
  { open: '<!--', close: '-->' },
  { open: '<![CDATA[', close: ']]>' },
  { open: '<?', close: '>' },
  { open: '<!', close: '>' }
];

/** The position after a comment, CDATA section, prolog or doctype starting at "open"; undefined for a tag. */
function skipMarkup(xml: string, open: number): number | undefined {
  const markup = SKIPPED_MARKUP.find((candidate) => xml.startsWith(candidate.open, open));
  if (!markup) {
    return undefined;
  }
  const end = xml.indexOf(markup.close, open + markup.open.length);
  return end < 0 ? xml.length : end + markup.close.length;
}

/** A parsed start or self-closing tag body (between "<" and ">"). */
function parseTag(body: string): XmlTag {
  const selfClosing = body.endsWith('/');
  const content = selfClosing ? body.slice(0, -1) : body;
  const nameEnd = content.search(/[\s/]/);
  const qualifiedName = nameEnd < 0 ? content : content.slice(0, nameEnd);
  return {
    localName: localNameOf(qualifiedName.trim()),
    attrs: nameEnd < 0 ? {} : parseAttrs(content.slice(nameEnd)),
    selfClosing
  };
}

/** Walk the document sequentially and call the visitor for every tag. */
export function scanXml(xml: string, visitor: XmlVisitor): void {
  const stack: string[] = [];
  let position = 0;

  while (position < xml.length) {
    const open = xml.indexOf('<', position);
    if (open < 0) {
      break;
    }
    const skipped = skipMarkup(xml, open);
    if (skipped !== undefined) {
      position = skipped;
      continue;
    }
    const close = xml.indexOf('>', open);
    if (close < 0) {
      break;
    }
    const body = xml.slice(open + 1, close);
    position = close + 1;
    if (body.startsWith('/')) {
      stack.pop();
      visitor.closeTag?.(localNameOf(body.slice(1).trim()), stack.length);
      continue;
    }
    const tag = parseTag(body);
    visitor.openTag?.(tag, stack.length);
    if (tag.selfClosing) {
      visitor.closeTag?.(tag.localName, stack.length);
    } else {
      stack.push(tag.localName);
    }
  }
}
