// Validate schemas/login-facet-v1.vectors.json against the Login facet v1 schema with Ajv (draft 2020-12, strict).
// Usage: node schemas/test-login-facet-vectors.cjs   (needs `ajv` resolvable, e.g. NODE_PATH=/path/to/node_modules)
const fs = require("node:fs");
const path = require("node:path");
const Ajv2020 = require("ajv/dist/2020");

const read = (name) => JSON.parse(fs.readFileSync(path.join(__dirname, name), "utf8"));
const validate = new Ajv2020({ strict: true, allErrors: false }).compile(read("login-facet-v1.schema.json"));
const vectors = read("login-facet-v1.vectors.json");

const failures = vectors.filter((v) => validate(v.facet) !== v.valid);
for (const v of failures) console.error("FAILED:", v.name);
if (failures.length) process.exit(1);
console.log(`ajv 2020: ${vectors.length} vectors OK`);
