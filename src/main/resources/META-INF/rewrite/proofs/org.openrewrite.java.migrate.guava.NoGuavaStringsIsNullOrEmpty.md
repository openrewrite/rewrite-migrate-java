# Edits that Facts 1 and 2 account for cannot be told apart by callers

Law `d2c00da6954b…` · forms edition 2 · relation: no caller can tell the programs apart · provenance: wanted by `org.openrewrite.java.migrate.guava.NoGuavaStringsIsNullOrEmpty`; evidence made against rewrite-migrate-java 3.84.0; re-issues conclusion `74db3cefd4f7…`

Where two programs differ only by edits that Facts 1 and 2 account for, no caller that starts after JVM startup can tell them apart.

- Law 1 · `Forms.CallerRecipeSafe` · proved by `Forms.caller_recipe_safe _`
  - Fact 1. `Strings.isNullOrEmpty(null)` returns `true` and changes nothing. · proved for guava 29.0-jre, guava 30.0-jre, guava 30.1-jre, guava 30.1.1-jre, guava 31.0.1-jre, guava 31.1-jre, guava 32.0.0-jre, guava 32.1.2-jre, guava 32.1.3-jre, guava 33.0.0-jre, guava 33.2.1-jre, guava 33.3.1-jre, guava 33.4.0-jre, guava 33.4.8-jre, guava 33.5.0-jre, guava 33.6.0-jre, guava 33.7.1-jre, guava 33.7.2-jre and guava 33.8.0-jre (body `efe1f4ac1c01…`)
  - Fact 2. `Strings.isNullOrEmpty(s)` with a string `s` that is not null acts like `s.isEmpty()`. · proved for guava 29.0-jre, guava 30.0-jre, guava 30.1-jre, guava 30.1.1-jre, guava 31.0.1-jre, guava 31.1-jre, guava 32.0.0-jre, guava 32.1.2-jre, guava 32.1.3-jre, guava 33.0.0-jre, guava 33.2.1-jre, guava 33.3.1-jre, guava 33.4.0-jre, guava 33.4.8-jre, guava 33.5.0-jre, guava 33.6.0-jre, guava 33.7.1-jre, guava 33.7.2-jre and guava 33.8.0-jre (body `efe1f4ac1c01…`)

## The Change

- Fact 1. `Strings.isNullOrEmpty(s)` → `s == null || s.isEmpty()`

  `Strings.isNullOrEmpty(null)` returns `true` and changes nothing.

- Fact 2. `Strings.isNullOrEmpty(s)` → `s == null || s.isEmpty()`

  `Strings.isNullOrEmpty(s)` with a string `s` that is not null acts like `s.isEmpty()`.

## Except

- Runs that start in a class initializer or in the JDK's start-up code.

## Assumes

- [A](#a) `java-observation:class-initialization-insensitive:v1`

## Evidence

`NoGuavaStringsIsNullOrEmptyTest.isNullOrEmptyOfParameter`, proved at JDK 17.0.20.1+1-LTS with com.google.guava:guava:29.0-jre.

Before:

```java
import com.google.common.base.Strings;

class A {
    String orDefault(String s) {
        if (Strings.isNullOrEmpty(s)) {
            return "default";
        }
        return s;
    }
}
```

After:

```java
class A {
    String orDefault(String s) {
        if (s == null || s.isEmpty()) {
            return "default";
        }
        return s;
    }
}
```

## Law 1

Where two programs differ only by edits that Facts 1 and 2 account for, no caller that starts after JVM startup can tell them apart.

Requires Fact 1 and Fact 2. Checked by lemmacheck conclusion and kernel, on the axioms propext, Classical.choice and Quot.sound.

<details><summary>Lean: Forms.CallerRecipeSafe</summary>

```lean
Forms.CallerRecipeSafe (Forms.Requires [Targets.IsNullOrEmptyNullStep, Targets.IsNullOrEmptyStringStep])
```

Proof: `Forms.caller_recipe_safe _`

</details>

## Fact 1

`Strings.isNullOrEmpty(null)` returns `true` and changes nothing.

Offered by the statement `claim_null` about `com/google/common/base/Strings.isNullOrEmpty(Ljava/lang/String;)Z`, proved for guava 29.0-jre, guava 30.0-jre, guava 30.1-jre, guava 30.1.1-jre, guava 31.0.1-jre, guava 31.1-jre, guava 32.0.0-jre, guava 32.1.2-jre, guava 32.1.3-jre, guava 33.0.0-jre, guava 33.2.1-jre, guava 33.3.1-jre, guava 33.4.0-jre, guava 33.4.8-jre, guava 33.5.0-jre, guava 33.6.0-jre, guava 33.7.1-jre, guava 33.7.2-jre and guava 33.8.0-jre (body `efe1f4ac1c01…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_null, statement 5b54e98fc752…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ : Jvm.Def},
      Observe.Hidden.EntersL W d₁.method (Jvm.InvokeKind.static Bool.false)
        { owner := "com/google/common/base/Strings", name := "isNullOrEmpty", descriptor := "(Ljava/lang/String;)Z" }
        { owner := "com/google/common/base/Strings", name := "isNullOrEmpty", descriptor := "(Ljava/lang/String;)Z" }) →
    W.P.body
          { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
            descriptor := "(Ljava/lang/String;)Z" } =
        Option.some Lib0.«com/google/common/base/Strings».«isNullOrEmpty(Ljava/lang/String;)Z» →
      W.V.ready₁ "com/google/common/base/Strings" →
        Observe.Hidden.EntersL W
            { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" }
            (Jvm.InvokeKind.static Bool.false)
            { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" }
            { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" } →
          W.P.body
                { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
                  descriptor := "(Ljava/lang/String;)Z" } =
              Option.some Lib0.«com/google/common/base/Platform».«stringIsNullOrEmpty(Ljava/lang/String;)Z» →
            W.V.ready₁ "com/google/common/base/Platform" →
              Forms.ActsAsValue (Jvm.InvokeKind.static Bool.false)
                { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
                  descriptor := "(Ljava/lang/String;)Z" }
                [] [Forms.Arg.null] [] (Forms.Result.value (Option.some (Jvm.Value.int 1#32))) W
```

</details>

## Fact 2

`Strings.isNullOrEmpty(s)` with a string `s` that is not null acts like `s.isEmpty()`.

Offered by the statement `claim_string` about `com/google/common/base/Strings.isNullOrEmpty(Ljava/lang/String;)Z`, proved for guava 29.0-jre, guava 30.0-jre, guava 30.1-jre, guava 30.1.1-jre, guava 31.0.1-jre, guava 31.1-jre, guava 32.0.0-jre, guava 32.1.2-jre, guava 32.1.3-jre, guava 33.0.0-jre, guava 33.2.1-jre, guava 33.3.1-jre, guava 33.4.0-jre, guava 33.4.8-jre, guava 33.5.0-jre, guava 33.6.0-jre, guava 33.7.1-jre, guava 33.7.2-jre and guava 33.8.0-jre (body `efe1f4ac1c01…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_string, statement 96cccebdd77d…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ : Jvm.Def},
      Observe.Hidden.EntersL W d₁.method (Jvm.InvokeKind.static Bool.false)
        { owner := "com/google/common/base/Strings", name := "isNullOrEmpty", descriptor := "(Ljava/lang/String;)Z" }
        { owner := "com/google/common/base/Strings", name := "isNullOrEmpty", descriptor := "(Ljava/lang/String;)Z" }) →
    W.P.body
          { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
            descriptor := "(Ljava/lang/String;)Z" } =
        Option.some Lib0.«com/google/common/base/Strings».«isNullOrEmpty(Ljava/lang/String;)Z» →
      W.V.ready₁ "com/google/common/base/Strings" →
        Observe.Hidden.EntersL W
            { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" }
            (Jvm.InvokeKind.static Bool.false)
            { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" }
            { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
              descriptor := "(Ljava/lang/String;)Z" } →
          W.P.body
                { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
                  descriptor := "(Ljava/lang/String;)Z" } =
              Option.some Lib0.«com/google/common/base/Platform».«stringIsNullOrEmpty(Ljava/lang/String;)Z» →
            W.V.ready₁ "com/google/common/base/Platform" →
              W.typed
                  { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
                    descriptor := "(Ljava/lang/String;)Z" }
                  { owner := "java/lang/String", name := "isEmpty", descriptor := "()Z" } "java/lang/String" →
                Observe.Hidden.OnlyClass W "java/lang/String" →
                  (∀ {d₂ : Jvm.Def},
                      Observe.Hidden.SiteOKT W
                        { owner := "com/google/common/base/Platform", name := "stringIsNullOrEmpty",
                          descriptor := "(Ljava/lang/String;)Z" }
                        d₂.method Jvm.InvokeKind.virtual
                        { owner := "java/lang/String", name := "isEmpty", descriptor := "()Z" } Jvm.InvokeKind.virtual
                        { owner := "java/lang/String", name := "isEmpty", descriptor := "()Z" } "java/lang/String") →
                    Forms.ReplacesCall (Jvm.InvokeKind.static Bool.false)
                      { owner := "com/google/common/base/Strings", name := "isNullOrEmpty",
                        descriptor := "(Ljava/lang/String;)Z" }
                      [Forms.Arg.pos 0] Jvm.InvokeKind.virtual
                      { owner := "java/lang/String", name := "isEmpty", descriptor := "()Z" } [Forms.Arg.pos 0]
                      [Forms.Pair.addr] 0 [] Bool.false (Forms.Res.intMap Forms.asBool) W
```

</details>

## Assumptions

### A

`java-observation:class-initialization-insensitive:v1`. Which classes have already been initialized is not observed: the classes a compared run touches have begun their initialization in both programs when the run starts, and no class's initialization state is compared.
