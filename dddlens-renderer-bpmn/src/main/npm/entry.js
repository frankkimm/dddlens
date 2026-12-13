// Renders a BPMN model to SVG with the viewer of bpmn-js. Random numbers have a fixed seed, so that identifiers in
// the image are the same on every run.
import Viewer from 'bpmn-js/lib/Viewer';

globalThis.renderBpmn = async function (xml) {
  let seed = 42;
  Math.random = () => {
    seed = (seed * 1103515245 + 12345) % 2147483648;
    return seed / 2147483648;
  };
  const container = document.createElement('div');
  document.documentElement.appendChild(container);
  const viewer = new Viewer({ container });
  try {
    const { warnings } = await viewer.importXML(xml);
    const { svg } = await viewer.saveSVG();
    return { svg, warnings: warnings.map((warning) => String(warning.message || warning)) };
  } finally {
    viewer.destroy();
    container.remove();
  }
};
