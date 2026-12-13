const join = (...p) => p.filter(Boolean).join('/').replace(/\/+/g, '/');
const dirname = (p) => p.replace(/\/[^/]*$/, '') || '/';
const basename = (p) => p.replace(/^.*\//, '');
export { join, dirname, basename };
export default { join, dirname, basename };
