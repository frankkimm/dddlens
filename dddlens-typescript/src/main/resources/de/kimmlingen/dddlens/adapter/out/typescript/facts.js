// Facts of one TypeScript file for dddlens, from the syntax tree of the TypeScript compiler (ts.createSourceFile).
// Runs in GraalJS without access to the host: it gets the text of a file and returns JSON; the analysed code is never
// executed. Expressions become small trees, so that Java can resolve addresses, routes and injections:
//   {k:'s',v}  string     {k:'n',v} number        {k:'id',v} identifier     {k:'p',o,n} property o.n
//   {k:'t',h,s:[{e,l}]} template literal          {k:'+',l,r} concatenation  {k:'c',f,a,line} call f(a)
//   {k:'new',f,a,line} new    {k:'o',p:{}} object      {k:'a',i:[]} array
//   {k:'fn',ps,pd,l,r,c} function: parameters, their defaults, local constants, returned expression, calls
//   {k:'if',t,f} the two branches of a condition
//   {k:'import',v} dynamic import of module v     {k:'?',x} anything else, with its text
(function () {
  const MAX_DEPTH = 24;

  function line(sf, node) {
    return sf.getLineAndCharacterOfPosition(node.getStart(sf)).line + 1;
  }

  function nameOf(name) {
    if (!name) {
      return null;
    }
    if (ts.isIdentifier(name) || ts.isStringLiteral(name) || ts.isPrivateIdentifier(name)) {
      return name.text;
    }
    return name.getText();
  }

  function collectCalls(sf, node, depth, out) {
    const visit = (child) => {
      if (ts.isCallExpression(child) || ts.isNewExpression(child)) {
        out.push(expr(sf, child, depth));
      }
      ts.forEachChild(child, visit);
    };
    ts.forEachChild(node, visit);
  }

  function fn(sf, node, depth) {
    const ps = node.parameters.map((p) => nameOf(p.name));
    // default values of the parameters, e.g. api = inject(OrdersApi)
    const pd = node.parameters.map((p) => (p.initializer ? expr(sf, p.initializer, depth + 1) : null));
    // constants declared at the top of a block body, e.g. const api = inject(OrdersApi)
    const l = [];
    if (node.body && ts.isBlock(node.body)) {
      node.body.statements.filter((s) => ts.isVariableStatement(s)).forEach((s) => s.declarationList.declarations
        .forEach((v) => {
          if (ts.isIdentifier(v.name) && v.initializer) {
            l.push({ name: v.name.text, e: expr(sf, v.initializer, depth + 1) });
          }
        }));
    }
    let r = null;
    if (node.body && !ts.isBlock(node.body)) {
      r = expr(sf, node.body, depth + 1);
    } else if (node.body) {
      const ret = node.body.statements.find((s) => ts.isReturnStatement(s) && s.expression);
      if (ret) {
        r = expr(sf, ret.expression, depth + 1);
      }
    }
    const c = [];
    if (node.body) {
      collectCalls(sf, node.body, depth + 1, c);
      if (!ts.isBlock(node.body) && ts.isCallExpression(node.body)) {
        c.unshift(expr(sf, node.body, depth + 1));
      }
    }
    return { k: 'fn', ps: ps, pd: pd, l: l, r: r, c: c };
  }

  function expr(sf, node, depth) {
    if (!node) {
      return null;
    }
    if (depth > MAX_DEPTH) {
      return { k: '?', x: node.getText(sf).slice(0, 120) };
    }
    const d = depth + 1;
    if (ts.isParenthesizedExpression(node) || ts.isAsExpression(node) || ts.isNonNullExpression(node)
      || ts.isTypeAssertionExpression(node) || (ts.isSatisfiesExpression && ts.isSatisfiesExpression(node))) {
      return expr(sf, node.expression, depth);
    }
    if (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) {
      return { k: 's', v: node.text };
    }
    if (ts.isNumericLiteral(node)) {
      return { k: 'n', v: node.text };
    }
    if (ts.isIdentifier(node)) {
      return { k: 'id', v: node.text };
    }
    if (node.kind === ts.SyntaxKind.ThisKeyword) {
      return { k: 'id', v: 'this' };
    }
    if (ts.isPropertyAccessExpression(node)) {
      return { k: 'p', o: expr(sf, node.expression, d), n: nameOf(node.name) };
    }
    if (ts.isTemplateExpression(node)) {
      return { k: 't', h: node.head.text, s: node.templateSpans.map((span) => ({ e: expr(sf, span.expression, d),
        l: span.literal.text })) };
    }
    if (ts.isBinaryExpression(node) && node.operatorToken.kind === ts.SyntaxKind.PlusToken) {
      return { k: '+', l: expr(sf, node.left, d), r: expr(sf, node.right, d) };
    }
    if (ts.isCallExpression(node)) {
      if (node.expression.kind === ts.SyntaxKind.ImportKeyword) {
        const arg = node.arguments[0];
        return { k: 'import', v: arg && ts.isStringLiteralLike(arg) ? arg.text : null };
      }
      return { k: 'c', f: expr(sf, node.expression, d), a: node.arguments.map((a) => expr(sf, a, d)),
        line: line(sf, node) };
    }
    if (ts.isNewExpression(node)) {
      return { k: 'new', f: expr(sf, node.expression, d), a: (node.arguments || []).map((a) => expr(sf, a, d)),
        line: line(sf, node) };
    }
    if (ts.isObjectLiteralExpression(node)) {
      const p = {};
      node.properties.forEach((prop) => {
        if (ts.isPropertyAssignment(prop)) {
          p[nameOf(prop.name)] = expr(sf, prop.initializer, d);
        } else if (ts.isShorthandPropertyAssignment(prop)) {
          p[nameOf(prop.name)] = { k: 'id', v: nameOf(prop.name) };
        } else if (ts.isMethodDeclaration(prop)) {
          p[nameOf(prop.name)] = fn(sf, prop, d);
        }
      });
      return { k: 'o', p: p };
    }
    if (ts.isArrayLiteralExpression(node)) {
      return { k: 'a', i: node.elements.map((e) => expr(sf, e, d)) };
    }
    if (ts.isArrowFunction(node) || ts.isFunctionExpression(node)) {
      return fn(sf, node, depth);
    }
    if (ts.isConditionalExpression(node)) {
      return { k: 'if', t: expr(sf, node.whenTrue, d), f: expr(sf, node.whenFalse, d) };
    }
    if (ts.isSpreadElement(node)) {
      return { k: 'sp', e: expr(sf, node.expression, d) };
    }
    return { k: '?', x: node.getText(sf).slice(0, 120) };
  }

  function modifiers(node) {
    const flags = ts.getCombinedModifierFlags ? ts.getCombinedModifierFlags(node) : 0;
    return {
      exported: (flags & ts.ModifierFlags.Export) !== 0,
      priv: (flags & ts.ModifierFlags.Private) !== 0 || (node.name && ts.isPrivateIdentifier(node.name)),
      readonly: (flags & ts.ModifierFlags.Readonly) !== 0,
      prop: (flags & (ts.ModifierFlags.Private | ts.ModifierFlags.Public | ts.ModifierFlags.Protected
        | ts.ModifierFlags.Readonly)) !== 0
    };
  }

  function decorators(sf, node) {
    const list = ts.getDecorators ? (ts.getDecorators(node) || []) : (node.decorators || []);
    return list.map((dec) => {
      const call = dec.expression;
      if (ts.isCallExpression(call)) {
        return { n: nameOf(call.expression.name || call.expression), a: call.arguments.map((a) => expr(sf, a, 0)) };
      }
      return { n: call.getText(sf), a: [] };
    });
  }

  function member(sf, node) {
    const mods = modifiers(node);
    const out = { name: nameOf(node.name), line: line(sf, node), priv: mods.priv };
    if (ts.isMethodDeclaration(node) || ts.isGetAccessorDeclaration(node)) {
      const f = fn(sf, node, 0);
      out.kind = 'method';
      out.ps = f.ps;
      out.c = f.c;
      out.r = f.r;
    } else if (ts.isPropertyDeclaration(node)) {
      out.kind = 'field';
      out.type = node.type ? node.type.getText(sf) : null;
      out.init = node.initializer ? expr(sf, node.initializer, 0) : null;
      out.readonly = mods.readonly;
    } else {
      return null;
    }
    return out;
  }

  function cls(sf, node) {
    const out = { name: node.name ? node.name.text : null, line: line(sf, node), exported: modifiers(node).exported,
      decorators: decorators(sf, node), members: [], ctor: [], heritage: [] };
    (node.heritageClauses || []).forEach((h) => h.types.forEach((t) => out.heritage.push(t.expression.getText(sf))));
    node.members.forEach((m) => {
      if (ts.isConstructorDeclaration(m)) {
        m.parameters.forEach((p) => out.ctor.push({ name: nameOf(p.name), type: p.type ? p.type.getText(sf) : null,
          prop: modifiers(p).prop }));
        const c = [];
        if (m.body) {
          collectCalls(sf, m.body, 0, c);
        }
        out.members.push({ name: 'constructor', kind: 'method', line: line(sf, m), ps: [], c: c, priv: false });
        return;
      }
      const facts = member(sf, m);
      if (facts) {
        out.members.push(facts);
      }
    });
    return out;
  }

  function facts(name, text) {
    const sf = ts.createSourceFile(name, text, ts.ScriptTarget.Latest, true);
    const out = { file: name, imports: [], consts: [], classes: [], functions: [], calls: [] };
    sf.statements.forEach((s) => {
      if (ts.isImportDeclaration(s) && ts.isStringLiteral(s.moduleSpecifier)) {
        const names = [];
        const clause = s.importClause;
        if (clause && clause.name) {
          names.push({ name: 'default', alias: clause.name.text });
        }
        if (clause && clause.namedBindings && ts.isNamedImports(clause.namedBindings)) {
          clause.namedBindings.elements.forEach((e) => names.push({ name: (e.propertyName || e.name).text,
            alias: e.name.text }));
        }
        out.imports.push({ from: s.moduleSpecifier.text, names: names });
      } else if (ts.isVariableStatement(s)) {
        const exported = modifiers(s).exported;
        s.declarationList.declarations.forEach((v) => {
          if (ts.isIdentifier(v.name)) {
            out.consts.push({ name: v.name.text, exported: exported, type: v.type ? v.type.getText(sf) : null,
              line: line(sf, v), e: v.initializer ? expr(sf, v.initializer, 0) : null });
          }
        });
      } else if (ts.isClassDeclaration(s)) {
        out.classes.push(cls(sf, s));
      } else if (ts.isFunctionDeclaration(s) && s.name) {
        const f = fn(sf, s, 0);
        out.functions.push({ name: s.name.text, line: line(sf, s), exported: modifiers(s).exported, ps: f.ps,
          r: f.r, c: f.c });
      } else if (ts.isExpressionStatement(s) && ts.isCallExpression(s.expression)) {
        out.calls.push(expr(sf, s.expression, 0));
      }
    });
    return out;
  }

  // the entry point for Java: an array of [name, text] pairs as JSON in, an array of facts as JSON out
  return function (files) {
    const result = [];
    JSON.parse(files).forEach((pair) => {
      try {
        result.push(facts(pair[0], pair[1]));
      } catch (e) {
        result.push({ file: pair[0], error: String(e) });
      }
    });
    return JSON.stringify(result);
  };
})()
