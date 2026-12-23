import { describe, expect, it } from "vitest";
import { TraceFormatError } from "../src/trace/parse";
import { describeError } from "../src/ui/loader";

describe("the loading error shown to the user", () => {
    it("names the file and the line of a schema error", () => {
        const error = new TraceFormatError(3, "u[0][7] must be one of idle, approach");

        expect(describeError("mixed.jsonl.gz", error)).toBe(
            "mixed.jsonl.gz, line 3: u[0][7] must be one of idle, approach",
        );
    });

    it("names the file of a whole-file error", () => {
        const error = new TraceFormatError(null, "the file is empty");

        expect(describeError("empty.jsonl", error)).toBe("empty.jsonl: the file is empty");
    });

    it("shows any other error", () => {
        expect(describeError("x.jsonl", new Error("disk"))).toBe("x.jsonl: disk");
        expect(describeError("x.jsonl", "odd")).toBe("x.jsonl: odd");
    });
});
