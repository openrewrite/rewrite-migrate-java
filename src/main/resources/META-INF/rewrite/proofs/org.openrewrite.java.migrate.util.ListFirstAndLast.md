# Edits that Facts 1 to 9 account for cannot be told apart by callers

Law `2cc6bea836f8…` · forms edition 2 · relation: no caller can tell the programs apart · provenance: wanted by `org.openrewrite.java.migrate.util.ListFirstAndLast`; evidence made against rewrite-migrate-java 3.84.0; re-issues conclusion `b2ca034d3285…`

Where two programs differ only by edits that Facts 1 to 9 account for, no caller that starts after JVM startup can tell them apart.

- Law 1 · `Forms.CallerRecipeSafe` · proved by `Forms.caller_recipe_safe _`
  - Fact 1. `list.get(0)` acts like `list.getFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getFirst()`. · proved for JDK 21.0.12.1+1-LTS (body `797b4b8e69e8…`)
  - Fact 2. `list.remove(0)` acts like `list.removeFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeFirst()`. · proved for JDK 21.0.12.1+1-LTS (body `68ffa9a2e5e0…`)
  - Fact 3. `list.add(0, e)` acts like `list.addFirst(e)` where the list runs the default `List.addFirst(e)`. · proved for JDK 21.0.12.1+1-LTS (body `f89f59e59d93…`)
  - Fact 4. `list.get(list.size() - 1)` acts like `list.getLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getLast()`. · proved for JDK 21.0.12.1+1-LTS (body `f4850e86dd2c…`)
  - Fact 5. `list.remove(list.size() - 1)` acts like `list.removeLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeLast()`. · proved for JDK 21.0.12.1+1-LTS (body `c8bcf7d2d69b…`)
  - Fact 6. `list.get(0)` acts like `list.getFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element. · proved for JDK 21.0.12.1+1-LTS (body `636ea51f4d6f…`)
  - Fact 7. `list.remove(0)` acts like `list.removeFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element. · proved for JDK 21.0.12.1+1-LTS (body `d9bd8016944d…`)
  - Fact 8. `list.get(list.size() - 1)` acts like `list.getLast()` on a list that runs `ArrayList`'s own methods and holds at least one element. · proved for JDK 21.0.12.1+1-LTS (body `636ea51f4d6f…`)
  - Fact 9. `list.remove(list.size() - 1)` acts like `list.removeLast()` on a list that runs `ArrayList`'s own methods and holds at least one element. · proved for JDK 21.0.12.1+1-LTS (body `d9bd8016944d…`)

## The Change

- Fact 1. `list.get(0)` → `list.getFirst()`

  `list.get(0)` acts like `list.getFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getFirst()`.

- Fact 2. `list.remove(0)` → `list.removeFirst()`

  `list.remove(0)` acts like `list.removeFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeFirst()`.

- Fact 3. `list.add(0, e)` → `list.addFirst(e)`

  `list.add(0, e)` acts like `list.addFirst(e)` where the list runs the default `List.addFirst(e)`.

- Fact 4. `list.get(list.size() - 1)` → `list.getLast()`

  `list.get(list.size() - 1)` acts like `list.getLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getLast()`.

- Fact 5. `list.remove(list.size() - 1)` → `list.removeLast()`

  `list.remove(list.size() - 1)` acts like `list.removeLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeLast()`.

- Fact 6. `list.get(0)` → `list.getFirst()`

  `list.get(0)` acts like `list.getFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element.

- Fact 7. `list.remove(0)` → `list.removeFirst()`

  `list.remove(0)` acts like `list.removeFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element.

- Fact 8. `list.get(list.size() - 1)` → `list.getLast()`

  `list.get(list.size() - 1)` acts like `list.getLast()` on a list that runs `ArrayList`'s own methods and holds at least one element.

- Fact 9. `list.remove(list.size() - 1)` → `list.removeLast()`

  `list.remove(list.size() - 1)` acts like `list.removeLast()` on a list that runs `ArrayList`'s own methods and holds at least one element.

## Except

- A rewritten call on a list that is empty, or on one where asking whether it is empty would change something.
- A rewritten call on a list whose class neither runs `List`'s own new method nor is an `ArrayList` that holds an element.
- Runs that start in a class initializer or in the JDK's start-up code.

## Assumes

- [A](#a) `java-observation:class-initialization-insensitive:v1`

## Evidence

`ListFirstAndLastTest.First.getFirst`, proved at JDK 21.0.12.1+1-LTS.

Before:

```java
import java.util.*;

class Foo {
    String bar(List<String> collection) {
        return collection.get(0);
    }
}
```

After:

```java
import java.util.*;

class Foo {
    String bar(List<String> collection) {
        return collection.getFirst();
    }
}
```

## Law 1

Where two programs differ only by edits that Facts 1 to 9 account for, no caller that starts after JVM startup can tell them apart.

Requires Fact 1, Fact 2, Fact 3, Fact 4, Fact 5, Fact 6, Fact 7, Fact 8 and Fact 9. Checked by lemmacheck conclusion and kernel, on the axioms propext, Classical.choice and Quot.sound.

<details><summary>Lean: Forms.CallerRecipeSafe</summary>

```lean
Forms.CallerRecipeSafe (Forms.Requires [Targets.GetFirstStepD, Targets.RemoveFirstStepD, Targets.AddFirstStepD, Targets.GetLastStepD, Targets.RemoveLastStepD, Targets.GetFirstStepAL, Targets.RemoveFirstStepAL, Targets.GetLastStepAL, Targets.RemoveLastStepAL])
```

Proof: `Forms.caller_recipe_safe _`

</details>

## Fact 1

`list.get(0)` acts like `list.getFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getFirst()`.

Offered by the statement `claim_first` about `java/util/List.getFirst()Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `797b4b8e69e8…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_first, statement 687b82ccae51…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ d₂ : Jvm.Def},
      Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" } Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }) →
    Observe.Hidden.MeetsOnly W { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" } →
      W.Q.body { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/List».«getFirst()Ljava/lang/Object;» →
        (∀ {d₁ : Jvm.Def},
            Observe.Hidden.SiteOK W d₁.method
              { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }) →
          (∀ {d₁ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method
                { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }) →
            Forms.ReplacesCall Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
              [Forms.Arg.pos 0, Forms.Arg.int 0#32] Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" } [Forms.Arg.pos 0]
              [Forms.Pair.addr] 0
              [Forms.asks { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                  (Forms.AnswersInt Jvm.InvokeKind.interface
                    { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" } 0#32),
                Forms.enters Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }
                  [Forms.Arg.pos 0]
                  { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }]
              Bool.false Forms.Res.vals W
```

</details>

## Fact 2

`list.remove(0)` acts like `list.removeFirst()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeFirst()`.

Offered by the statement `claim_removeFirst` about `java/util/List.removeFirst()Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `68ffa9a2e5e0…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_removeFirst, statement 362866ce2a39…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ d₂ : Jvm.Def},
      Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
        Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }) →
    Observe.Hidden.MeetsOnly W
        { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" } →
      W.Q.body { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/List».«removeFirst()Ljava/lang/Object;» →
        (∀ {d₁ : Jvm.Def},
            Observe.Hidden.SiteOK W d₁.method
              { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }) →
          (∀ {d₁ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method
                { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }) →
            Forms.ReplacesCall Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
              [Forms.Arg.pos 0, Forms.Arg.int 0#32] Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
              [Forms.Arg.pos 0] [Forms.Pair.addr] 0
              [Forms.asks { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                  (Forms.AnswersInt Jvm.InvokeKind.interface
                    { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" } 0#32),
                Forms.enters Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
                  [Forms.Arg.pos 0]
                  { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }]
              Bool.false Forms.Res.vals W
```

</details>

## Fact 3

`list.add(0, e)` acts like `list.addFirst(e)` where the list runs the default `List.addFirst(e)`.

Offered by the statement `claim_addFirst` about `java/util/List.addFirst(Ljava/lang/Object;)V`, proved for JDK 21.0.12.1+1-LTS (body `f89f59e59d93…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_addFirst, statement 2ff155ec4dcc…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ d₂ : Jvm.Def},
      Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }
        Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }) →
    Observe.Hidden.MeetsOnly W
        { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" } →
      W.Q.body { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" } =
          Option.some JDK21.«java/util/List».«addFirst(Ljava/lang/Object;)V» →
        (∀ {d₁ : Jvm.Def},
            Observe.Hidden.SiteOK W d₁.method
              { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }
              Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "add", descriptor := "(ILjava/lang/Object;)V" }
              Jvm.InvokeKind.interface
              { owner := "java/util/List", name := "add", descriptor := "(ILjava/lang/Object;)V" }) →
          Forms.ReplacesCall Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "add", descriptor := "(ILjava/lang/Object;)V" }
            [Forms.Arg.pos 0, Forms.Arg.int 0#32, Forms.Arg.pos 1] Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }
            [Forms.Arg.pos 0, Forms.Arg.pos 1] [Forms.Pair.addr, Forms.Pair.ref] 0
            [Forms.enters Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }
                [Forms.Arg.pos 0, Forms.Arg.pos 1]
                { owner := "java/util/List", name := "addFirst", descriptor := "(Ljava/lang/Object;)V" }]
            Bool.false Forms.Res.vals W
```

</details>

## Fact 4

`list.get(list.size() - 1)` acts like `list.getLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.getLast()`.

Offered by the statement `claim_last` about `java/util/List.getLast()Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `f4850e86dd2c…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_last, statement 9d2db33cd384…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ d₂ : Jvm.Def},
      Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" } Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }) →
    Observe.Hidden.MeetsOnly W { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" } →
      W.Q.body { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/List».«getLast()Ljava/lang/Object;» →
        (∀ {d₁ : Jvm.Def},
            Observe.Hidden.SiteOK W d₁.method
              { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }) →
          (∀ {d₁ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method
                { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface { owner := "java/util/List", name := "size", descriptor := "()I" }
                Jvm.InvokeKind.interface { owner := "java/util/List", name := "size", descriptor := "()I" }) →
            (∀ {d₁ : Jvm.Def},
                Observe.Hidden.SiteOK W d₁.method
                  { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }
                  Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                  Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }) →
              Forms.ReplacesSizeLess Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "size", descriptor := "()I" }
                { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" } 0
                [Forms.asks { owner := "java/util/List", name := "size", descriptor := "()I" }
                    (Forms.AnswersInt Jvm.InvokeKind.interface
                      { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" } 0#32),
                  Forms.enters Jvm.InvokeKind.interface
                    { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }
                    [Forms.Arg.pos 0]
                    { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }]
                W
```

</details>

## Fact 5

`list.remove(list.size() - 1)` acts like `list.removeLast()` where asking `list.isEmpty()` there would answer `false` and change nothing, and the list runs the default `List.removeLast()`.

Offered by the statement `claim_removeLast` about `java/util/List.removeLast()Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `c8bcf7d2d69b…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_removeLast, statement 3b4649c94240…</summary>

```lean
∀ (W : Observe.Hidden.World),
  (∀ {d₁ d₂ : Jvm.Def},
      Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
        Jvm.InvokeKind.interface
        { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }) →
    Observe.Hidden.MeetsOnly W
        { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" } →
      W.Q.body { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/List».«removeLast()Ljava/lang/Object;» →
        (∀ {d₁ : Jvm.Def},
            Observe.Hidden.SiteOK W d₁.method
              { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }
              Jvm.InvokeKind.interface { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" }) →
          (∀ {d₁ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method
                { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface { owner := "java/util/List", name := "size", descriptor := "()I" }
                Jvm.InvokeKind.interface { owner := "java/util/List", name := "size", descriptor := "()I" }) →
            (∀ {d₁ : Jvm.Def},
                Observe.Hidden.SiteOK W d₁.method
                  { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
                  Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                  Jvm.InvokeKind.interface
                  { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }) →
              Forms.ReplacesSizeLess Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "size", descriptor := "()I" }
                { owner := "java/util/List", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" } 0
                [Forms.asks { owner := "java/util/List", name := "size", descriptor := "()I" }
                    (Forms.AnswersInt Jvm.InvokeKind.interface
                      { owner := "java/util/List", name := "isEmpty", descriptor := "()Z" } 0#32),
                  Forms.enters Jvm.InvokeKind.interface
                    { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
                    [Forms.Arg.pos 0]
                    { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }]
                W
```

</details>

## Fact 6

`list.get(0)` acts like `list.getFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element.

Offered by the statement `claim_firstAL` about `java/util/ArrayList.get(I)Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `636ea51f4d6f…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_firstAL, statement 74e65d1064fe…</summary>

```lean
∀ (W : Observe.Hidden.World),
  W.P.body { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" } =
      Option.some JDK21.«java/util/ArrayList».«get(I)Ljava/lang/Object;» →
    Observe.Hidden.FieldL W { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
      (∀ {d₁ d₂ : Jvm.Def},
          Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }
            Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }) →
        Observe.Hidden.MeetsOnly W
            { owner := "java/util/ArrayList", name := "getFirst", descriptor := "()Ljava/lang/Object;" } →
          W.Q.body { owner := "java/util/ArrayList", name := "getFirst", descriptor := "()Ljava/lang/Object;" } =
              Option.some JDK21.«java/util/ArrayList».«getFirst()Ljava/lang/Object;» →
            Observe.Hidden.EntersL W
                { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                (Jvm.InvokeKind.static Bool.false)
                { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } →
              W.P.body { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } =
                  Option.some JDK21.«java/util/Objects».«checkIndex(II)I» →
                W.V.ready₁ "java/util/Objects" →
                  Observe.Hidden.EntersL W { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                      (Jvm.InvokeKind.static Bool.false)
                      { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                        descriptor := "(IILjava/util/function/BiFunction;)I" }
                      { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                        descriptor := "(IILjava/util/function/BiFunction;)I" } →
                    W.P.body
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" } =
                        Option.some
                          JDK21.«jdk/internal/util/Preconditions».«checkIndex(IILjava/util/function/BiFunction;)I» →
                      W.V.ready₁ "jdk/internal/util/Preconditions" →
                        W.V.fld { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                            { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                          Observe.Hidden.FieldRK W
                              { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                              { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                              { owner := "java/util/ArrayList", name := "getFirst",
                                descriptor := "()Ljava/lang/Object;" }
                              { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
                              { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                            Observe.Hidden.SiteOK W
                                { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                                { owner := "java/util/ArrayList", name := "getFirst",
                                  descriptor := "()Ljava/lang/Object;" }
                                Jvm.InvokeKind.virtual
                                { owner := "java/util/ArrayList", name := "elementData",
                                  descriptor := "(I)Ljava/lang/Object;" }
                                Jvm.InvokeKind.virtual
                                { owner := "java/util/ArrayList", name := "elementData",
                                  descriptor := "(I)Ljava/lang/Object;" } →
                              Forms.ReplacesCall Jvm.InvokeKind.interface
                                { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                                [Forms.Arg.pos 0, Forms.Arg.int 0#32] Jvm.InvokeKind.interface
                                { owner := "java/util/List", name := "getFirst", descriptor := "()Ljava/lang/Object;" }
                                [Forms.Arg.pos 0] [Forms.Pair.addr] 1
                                [Forms.enters Jvm.InvokeKind.interface
                                    { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                                    [Forms.Arg.pos 0, Forms.Arg.int 0#32]
                                    { owner := "java/util/ArrayList", name := "get",
                                      descriptor := "(I)Ljava/lang/Object;" },
                                  Forms.enters Jvm.InvokeKind.interface
                                    { owner := "java/util/List", name := "getFirst",
                                      descriptor := "()Ljava/lang/Object;" }
                                    [Forms.Arg.pos 0]
                                    { owner := "java/util/ArrayList", name := "getFirst",
                                      descriptor := "()Ljava/lang/Object;" },
                                  Forms.fieldInt "java/util/ArrayList" "size" 0 0, Forms.positive 0]
                                Bool.false Forms.Res.vals W
```

</details>

## Fact 7

`list.remove(0)` acts like `list.removeFirst()` on a list that runs `ArrayList`'s own methods and holds at least one element.

Offered by the statement `claim_removeFirstAL` about `java/util/ArrayList.remove(I)Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `d9bd8016944d…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_removeFirstAL, statement c950ff5c2b24…</summary>

```lean
∀ (W : Observe.Hidden.World),
  W.P.body { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" } =
      Option.some JDK21.«java/util/ArrayList».«remove(I)Ljava/lang/Object;» →
    Observe.Hidden.FieldL W { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
      (∀ {d₁ d₂ : Jvm.Def},
          Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }
            Jvm.InvokeKind.interface
            { owner := "java/util/List", name := "removeFirst", descriptor := "()Ljava/lang/Object;" }) →
        Observe.Hidden.MeetsOnly W
            { owner := "java/util/ArrayList", name := "removeFirst", descriptor := "()Ljava/lang/Object;" } →
          W.Q.body { owner := "java/util/ArrayList", name := "removeFirst", descriptor := "()Ljava/lang/Object;" } =
              Option.some JDK21.«java/util/ArrayList».«removeFirst()Ljava/lang/Object;» →
            Observe.Hidden.EntersL W
                { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                (Jvm.InvokeKind.static Bool.false)
                { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } →
              W.P.body { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } =
                  Option.some JDK21.«java/util/Objects».«checkIndex(II)I» →
                W.V.ready₁ "java/util/Objects" →
                  Observe.Hidden.EntersL W { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                      (Jvm.InvokeKind.static Bool.false)
                      { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                        descriptor := "(IILjava/util/function/BiFunction;)I" }
                      { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                        descriptor := "(IILjava/util/function/BiFunction;)I" } →
                    W.P.body
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" } =
                        Option.some
                          JDK21.«jdk/internal/util/Preconditions».«checkIndex(IILjava/util/function/BiFunction;)I» →
                      W.V.ready₁ "jdk/internal/util/Preconditions" →
                        Observe.Hidden.FieldL W
                            { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                            { owner := "java/util/ArrayList", name := "elementData",
                              type := (Jvm.JType.obj "java/lang/Object").arr }
                            Bool.false
                            { owner := "java/util/ArrayList", name := "elementData",
                              type := (Jvm.JType.obj "java/lang/Object").arr } →
                          W.V.fld
                              { owner := "java/util/ArrayList", name := "elementData",
                                type := (Jvm.JType.obj "java/lang/Object").arr }
                              { owner := "java/util/ArrayList", name := "elementData",
                                type := (Jvm.JType.obj "java/lang/Object").arr } →
                            W.V.fld { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                                { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                              Observe.Hidden.FieldRK W
                                  { owner := "java/util/ArrayList", name := "remove",
                                    descriptor := "(I)Ljava/lang/Object;" }
                                  { owner := "java/util/ArrayList", name := "elementData",
                                    type := (Jvm.JType.obj "java/lang/Object").arr }
                                  { owner := "java/util/ArrayList", name := "removeFirst",
                                    descriptor := "()Ljava/lang/Object;" }
                                  { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
                                  { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                                Observe.Hidden.FieldRK W
                                    { owner := "java/util/ArrayList", name := "remove",
                                      descriptor := "(I)Ljava/lang/Object;" }
                                    { owner := "java/util/ArrayList", name := "elementData",
                                      type := (Jvm.JType.obj "java/lang/Object").arr }
                                    { owner := "java/util/ArrayList", name := "removeFirst",
                                      descriptor := "()Ljava/lang/Object;" }
                                    { owner := "java/util/ArrayList", name := "elementData",
                                      type := (Jvm.JType.obj "java/lang/Object").arr }
                                    Bool.false
                                    { owner := "java/util/ArrayList", name := "elementData",
                                      type := (Jvm.JType.obj "java/lang/Object").arr } →
                                  Observe.Hidden.Inv.Stable W.V W.I →
                                    Observe.Hidden.SiteOK W
                                        { owner := "java/util/ArrayList", name := "remove",
                                          descriptor := "(I)Ljava/lang/Object;" }
                                        { owner := "java/util/ArrayList", name := "removeFirst",
                                          descriptor := "()Ljava/lang/Object;" }
                                        Jvm.InvokeKind.virtual
                                        { owner := "java/util/ArrayList", name := "fastRemove",
                                          descriptor := "([Ljava/lang/Object;I)V" }
                                        Jvm.InvokeKind.virtual
                                        { owner := "java/util/ArrayList", name := "fastRemove",
                                          descriptor := "([Ljava/lang/Object;I)V" } →
                                      Forms.ReplacesCall Jvm.InvokeKind.interface
                                        { owner := "java/util/List", name := "remove",
                                          descriptor := "(I)Ljava/lang/Object;" }
                                        [Forms.Arg.pos 0, Forms.Arg.int 0#32] Jvm.InvokeKind.interface
                                        { owner := "java/util/List", name := "removeFirst",
                                          descriptor := "()Ljava/lang/Object;" }
                                        [Forms.Arg.pos 0] [Forms.Pair.addr] 1
                                        [Forms.enters Jvm.InvokeKind.interface
                                            { owner := "java/util/List", name := "remove",
                                              descriptor := "(I)Ljava/lang/Object;" }
                                            [Forms.Arg.pos 0, Forms.Arg.int 0#32]
                                            { owner := "java/util/ArrayList", name := "remove",
                                              descriptor := "(I)Ljava/lang/Object;" },
                                          Forms.enters Jvm.InvokeKind.interface
                                            { owner := "java/util/List", name := "removeFirst",
                                              descriptor := "()Ljava/lang/Object;" }
                                            [Forms.Arg.pos 0]
                                            { owner := "java/util/ArrayList", name := "removeFirst",
                                              descriptor := "()Ljava/lang/Object;" },
                                          Forms.fieldInt "java/util/ArrayList" "size" 0 0, Forms.positive 0]
                                        Bool.false Forms.Res.vals W
```

</details>

## Fact 8

`list.get(list.size() - 1)` acts like `list.getLast()` on a list that runs `ArrayList`'s own methods and holds at least one element.

Offered by the statement `claim_lastAL` about `java/util/ArrayList.get(I)Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `636ea51f4d6f…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_lastAL, statement 5cb38e6e495f…</summary>

```lean
∀ (W : Observe.Hidden.World),
  W.P.body { owner := "java/util/ArrayList", name := "size", descriptor := "()I" } =
      Option.some JDK21.«java/util/ArrayList».«size()I» →
    Observe.Hidden.FieldL W { owner := "java/util/ArrayList", name := "size", descriptor := "()I" }
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
      W.P.body { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/ArrayList».«get(I)Ljava/lang/Object;» →
        Observe.Hidden.FieldL W { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
            { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
            { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
          (∀ {d₁ d₂ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "getLast", descriptor := "()Ljava/lang/Object;" }) →
            Observe.Hidden.MeetsOnly W
                { owner := "java/util/ArrayList", name := "getLast", descriptor := "()Ljava/lang/Object;" } →
              W.Q.body { owner := "java/util/ArrayList", name := "getLast", descriptor := "()Ljava/lang/Object;" } =
                  Option.some JDK21.«java/util/ArrayList».«getLast()Ljava/lang/Object;» →
                Observe.Hidden.EntersL W
                    { owner := "java/util/ArrayList", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                    (Jvm.InvokeKind.static Bool.false)
                    { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                    { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } →
                  W.P.body { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } =
                      Option.some JDK21.«java/util/Objects».«checkIndex(II)I» →
                    W.V.ready₁ "java/util/Objects" →
                      Observe.Hidden.EntersL W
                          { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                          (Jvm.InvokeKind.static Bool.false)
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" }
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" } →
                        W.P.body
                              { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                                descriptor := "(IILjava/util/function/BiFunction;)I" } =
                            Option.some
                              JDK21.«jdk/internal/util/Preconditions».«checkIndex(IILjava/util/function/BiFunction;)I» →
                          W.V.ready₁ "jdk/internal/util/Preconditions" →
                            W.V.fld { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                                { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                              Observe.Hidden.FieldRK W
                                  { owner := "java/util/ArrayList", name := "get",
                                    descriptor := "(I)Ljava/lang/Object;" }
                                  { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                                  { owner := "java/util/ArrayList", name := "getLast",
                                    descriptor := "()Ljava/lang/Object;" }
                                  { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
                                  { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                                Observe.Hidden.SiteOK W
                                    { owner := "java/util/ArrayList", name := "get",
                                      descriptor := "(I)Ljava/lang/Object;" }
                                    { owner := "java/util/ArrayList", name := "getLast",
                                      descriptor := "()Ljava/lang/Object;" }
                                    Jvm.InvokeKind.virtual
                                    { owner := "java/util/ArrayList", name := "elementData",
                                      descriptor := "(I)Ljava/lang/Object;" }
                                    Jvm.InvokeKind.virtual
                                    { owner := "java/util/ArrayList", name := "elementData",
                                      descriptor := "(I)Ljava/lang/Object;" } →
                                  Forms.ReplacesSizeLess Jvm.InvokeKind.interface
                                    { owner := "java/util/List", name := "size", descriptor := "()I" }
                                    { owner := "java/util/List", name := "get", descriptor := "(I)Ljava/lang/Object;" }
                                    { owner := "java/util/List", name := "getLast",
                                      descriptor := "()Ljava/lang/Object;" }
                                    1
                                    [Forms.enters Jvm.InvokeKind.interface
                                        { owner := "java/util/List", name := "size", descriptor := "()I" }
                                        [Forms.Arg.pos 0]
                                        { owner := "java/util/ArrayList", name := "size", descriptor := "()I" },
                                      Forms.enters Jvm.InvokeKind.interface
                                        { owner := "java/util/List", name := "get",
                                          descriptor := "(I)Ljava/lang/Object;" }
                                        [Forms.Arg.pos 0, Forms.Arg.intLess 0 1#32]
                                        { owner := "java/util/ArrayList", name := "get",
                                          descriptor := "(I)Ljava/lang/Object;" },
                                      Forms.enters Jvm.InvokeKind.interface
                                        { owner := "java/util/List", name := "getLast",
                                          descriptor := "()Ljava/lang/Object;" }
                                        [Forms.Arg.pos 0]
                                        { owner := "java/util/ArrayList", name := "getLast",
                                          descriptor := "()Ljava/lang/Object;" },
                                      Forms.fieldInt "java/util/ArrayList" "size" 0 0, Forms.positive 0]
                                    W
```

</details>

## Fact 9

`list.remove(list.size() - 1)` acts like `list.removeLast()` on a list that runs `ArrayList`'s own methods and holds at least one element.

Offered by the statement `claim_removeLastAL` about `java/util/ArrayList.remove(I)Ljava/lang/Object;`, proved for JDK 21.0.12.1+1-LTS (body `d9bd8016944d…`). Checked by kernel, lemmacheck hidden, Lean paranoid, lean4lean, nanoda, con-leche, con-ron and Lean default.

<details><summary>Lean: claim_removeLastAL, statement 152ae799ffff…</summary>

```lean
∀ (W : Observe.Hidden.World),
  W.P.body { owner := "java/util/ArrayList", name := "size", descriptor := "()I" } =
      Option.some JDK21.«java/util/ArrayList».«size()I» →
    Observe.Hidden.FieldL W { owner := "java/util/ArrayList", name := "size", descriptor := "()I" }
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
        { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
      W.P.body { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" } =
          Option.some JDK21.«java/util/ArrayList».«remove(I)Ljava/lang/Object;» →
        Observe.Hidden.FieldL W
            { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
            { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } Bool.false
            { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
          (∀ {d₁ d₂ : Jvm.Def},
              Observe.Hidden.SiteOK W d₁.method d₂.method Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }
                Jvm.InvokeKind.interface
                { owner := "java/util/List", name := "removeLast", descriptor := "()Ljava/lang/Object;" }) →
            Observe.Hidden.MeetsOnly W
                { owner := "java/util/ArrayList", name := "removeLast", descriptor := "()Ljava/lang/Object;" } →
              W.Q.body { owner := "java/util/ArrayList", name := "removeLast", descriptor := "()Ljava/lang/Object;" } =
                  Option.some JDK21.«java/util/ArrayList».«removeLast()Ljava/lang/Object;» →
                Observe.Hidden.EntersL W
                    { owner := "java/util/ArrayList", name := "remove", descriptor := "(I)Ljava/lang/Object;" }
                    (Jvm.InvokeKind.static Bool.false)
                    { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                    { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } →
                  W.P.body { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" } =
                      Option.some JDK21.«java/util/Objects».«checkIndex(II)I» →
                    W.V.ready₁ "java/util/Objects" →
                      Observe.Hidden.EntersL W
                          { owner := "java/util/Objects", name := "checkIndex", descriptor := "(II)I" }
                          (Jvm.InvokeKind.static Bool.false)
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" }
                          { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                            descriptor := "(IILjava/util/function/BiFunction;)I" } →
                        W.P.body
                              { owner := "jdk/internal/util/Preconditions", name := "checkIndex",
                                descriptor := "(IILjava/util/function/BiFunction;)I" } =
                            Option.some
                              JDK21.«jdk/internal/util/Preconditions».«checkIndex(IILjava/util/function/BiFunction;)I» →
                          W.V.ready₁ "jdk/internal/util/Preconditions" →
                            Observe.Hidden.FieldL W
                                { owner := "java/util/ArrayList", name := "remove",
                                  descriptor := "(I)Ljava/lang/Object;" }
                                { owner := "java/util/ArrayList", name := "elementData",
                                  type := (Jvm.JType.obj "java/lang/Object").arr }
                                Bool.false
                                { owner := "java/util/ArrayList", name := "elementData",
                                  type := (Jvm.JType.obj "java/lang/Object").arr } →
                              W.V.fld
                                  { owner := "java/util/ArrayList", name := "elementData",
                                    type := (Jvm.JType.obj "java/lang/Object").arr }
                                  { owner := "java/util/ArrayList", name := "elementData",
                                    type := (Jvm.JType.obj "java/lang/Object").arr } →
                                W.V.fld { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                                    { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                                  Observe.Hidden.FieldRK W
                                      { owner := "java/util/ArrayList", name := "remove",
                                        descriptor := "(I)Ljava/lang/Object;" }
                                      { owner := "java/util/ArrayList", name := "elementData",
                                        type := (Jvm.JType.obj "java/lang/Object").arr }
                                      { owner := "java/util/ArrayList", name := "removeLast",
                                        descriptor := "()Ljava/lang/Object;" }
                                      { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int }
                                      Bool.false
                                      { owner := "java/util/ArrayList", name := "size", type := Jvm.JType.int } →
                                    Observe.Hidden.FieldRK W
                                        { owner := "java/util/ArrayList", name := "remove",
                                          descriptor := "(I)Ljava/lang/Object;" }
                                        { owner := "java/util/ArrayList", name := "elementData",
                                          type := (Jvm.JType.obj "java/lang/Object").arr }
                                        { owner := "java/util/ArrayList", name := "removeLast",
                                          descriptor := "()Ljava/lang/Object;" }
                                        { owner := "java/util/ArrayList", name := "elementData",
                                          type := (Jvm.JType.obj "java/lang/Object").arr }
                                        Bool.false
                                        { owner := "java/util/ArrayList", name := "elementData",
                                          type := (Jvm.JType.obj "java/lang/Object").arr } →
                                      Observe.Hidden.Inv.Stable W.V W.I →
                                        Observe.Hidden.SiteOK W
                                            { owner := "java/util/ArrayList", name := "remove",
                                              descriptor := "(I)Ljava/lang/Object;" }
                                            { owner := "java/util/ArrayList", name := "removeLast",
                                              descriptor := "()Ljava/lang/Object;" }
                                            Jvm.InvokeKind.virtual
                                            { owner := "java/util/ArrayList", name := "fastRemove",
                                              descriptor := "([Ljava/lang/Object;I)V" }
                                            Jvm.InvokeKind.virtual
                                            { owner := "java/util/ArrayList", name := "fastRemove",
                                              descriptor := "([Ljava/lang/Object;I)V" } →
                                          Forms.ReplacesSizeLess Jvm.InvokeKind.interface
                                            { owner := "java/util/List", name := "size", descriptor := "()I" }
                                            { owner := "java/util/List", name := "remove",
                                              descriptor := "(I)Ljava/lang/Object;" }
                                            { owner := "java/util/List", name := "removeLast",
                                              descriptor := "()Ljava/lang/Object;" }
                                            1
                                            [Forms.enters Jvm.InvokeKind.interface
                                                { owner := "java/util/List", name := "size", descriptor := "()I" }
                                                [Forms.Arg.pos 0]
                                                { owner := "java/util/ArrayList", name := "size", descriptor := "()I" },
                                              Forms.enters Jvm.InvokeKind.interface
                                                { owner := "java/util/List", name := "remove",
                                                  descriptor := "(I)Ljava/lang/Object;" }
                                                [Forms.Arg.pos 0, Forms.Arg.intLess 0 1#32]
                                                { owner := "java/util/ArrayList", name := "remove",
                                                  descriptor := "(I)Ljava/lang/Object;" },
                                              Forms.enters Jvm.InvokeKind.interface
                                                { owner := "java/util/List", name := "removeLast",
                                                  descriptor := "()Ljava/lang/Object;" }
                                                [Forms.Arg.pos 0]
                                                { owner := "java/util/ArrayList", name := "removeLast",
                                                  descriptor := "()Ljava/lang/Object;" },
                                              Forms.fieldInt "java/util/ArrayList" "size" 0 0, Forms.positive 0]
                                            W
```

</details>

## Assumptions

### A

`java-observation:class-initialization-insensitive:v1`. Which classes have already been initialized is not observed: the classes a compared run touches have begun their initialization in both programs when the run starts, and no class's initialization state is compared.
