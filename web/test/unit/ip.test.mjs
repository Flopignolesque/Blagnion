import { test } from "node:test";
import assert from "node:assert/strict";
import { ipBucket } from "../../src/ip.js";

test("IPv4 inchangée", () => {
  assert.equal(ipBucket("203.0.113.7"), "203.0.113.7");
  assert.equal(ipBucket("::ffff:203.0.113.7"), "203.0.113.7");
});

test("IPv6 regroupée par /56", () => {
  const a = ipBucket("2001:db8:1234:5678:aaaa:bbbb:cccc:dddd");
  assert.equal(a, "2001:db8:1234:5600::/56");
  assert.equal(ipBucket(a), a);
  assert.equal(ipBucket("2001:0db8:1234:5678::1"), a);
  assert.equal(ipBucket("2001:DB8:1234:5678:ffff::"), a);
  assert.equal(ipBucket("2001:db8:1234:5679::1"), a);
  assert.notEqual(ipBucket("2001:db8:1234:5700::1"), a);
  assert.equal(ipBucket("2001:db8::1"), "2001:db8:0:0::/56");
  assert.equal(ipBucket("::1"), "0:0:0:0::/56");
});
