import { test } from 'node:test';
import assert from 'node:assert/strict';

import { scanXml, type XmlTag } from '../../../lib/repository/xml-scanner.js';

function tags(xml: string): Array<{ tag: XmlTag; depth: number }> {
  const result: Array<{ tag: XmlTag; depth: number }> = [];
  scanXml(xml, { openTag: (tag, depth) => result.push({ tag, depth }) });
  return result;
}

test('scanXml reports local names in lower case, attributes with prefix and the nesting depth', () => {
  const [definitions, process, start] = tags(
    '<?xml version="1.0"?><bpmn:definitions id="D"><bpmn:process id="P" isExecutable="true"><bpmn:startEvent id="S" /></bpmn:process></bpmn:definitions>'
  );
  assert.deepEqual(definitions, {
    tag: { localName: 'definitions', attrs: { id: 'D' }, selfClosing: false },
    depth: 0
  });
  assert.deepEqual(process?.tag.attrs, { id: 'P', isExecutable: 'true' });
  assert.equal(process?.depth, 1);
  assert.deepEqual(start, { tag: { localName: 'startevent', attrs: { id: 'S' }, selfClosing: true }, depth: 2 });
});

test('scanXml decodes entities in attribute values and skips comments and CDATA', () => {
  const [output] = tags(
    '<!-- <ignored attr="x"/> --><zeebe:output source="=a &lt; b &amp;&amp; &quot;c&quot; &#x41;&#66;" target=\'t\'><![CDATA[<not a tag>]]></zeebe:output>'
  );
  assert.equal(output?.tag.attrs['source'], '=a < b && "c" AB');
  assert.equal(output?.tag.attrs['target'], 't');
});

test('scanXml pairs close tags with the depth of their open tag', () => {
  const closed: Array<[string, number]> = [];
  scanXml('<outer><inner><leaf/></inner></outer>', { closeTag: (name, depth) => closed.push([name, depth]) });
  assert.deepEqual(closed, [
    ['leaf', 2],
    ['inner', 1],
    ['outer', 0]
  ]);
});
