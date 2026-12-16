#!/usr/bin/env python3

from __future__ import annotations

import argparse
import itertools
import sys
from collections.abc import Iterable, Iterator
from functools import cached_property, partial
from pathlib import Path
from typing import Any, Protocol, Self
from xml.etree import ElementTree as ET


class FailureCallback(Protocol):
    def __call__(
        self,
        path: Path,
        errors: Iterable[tuple[str, Iterable[Issue]]],
        warnings: Iterable[tuple[str, Iterable[Issue]]],
    ) -> None: ...


class Issue:
    @classmethod
    def parse(cls, issue: dict[str, Any]) -> list[Self]:
        locations: list[dict[str, str]] = issue['location']
        return [
            cls(
                id=issue['id'],
                severity=issue['severity'],
                file=location['file'],
                lineno=location.get('line'),
                message=issue['message'],
                error_line_1=issue.get('errorLine1'),
                error_line_2=issue.get('errorLine2'),
            )
            for location in locations
        ]

    def __init__(
        self,
        id: str,  # ruff: ignore[builtin-argument-shadowing]
        severity: str,
        file: str,
        lineno: str | None,
        message: str,
        error_line_1: str | None,
        error_line_2: str | None,
        **kwargs: object,
    ) -> None:
        self.id = id
        self.severity = severity
        self.file = file
        self.lineno = int(lineno) if lineno else None
        self.message = message
        self.error_line_1 = error_line_1
        self.error_line_2 = error_line_2

    @property
    def is_error(self) -> bool:
        return self.severity == 'Error'

    @property
    def is_warning(self) -> bool:
        return self.severity == 'Warning'


class Result:
    def __init__(self, issues: list[Issue]) -> None:
        self.issues = issues
        if self.errors:
            self._status = 'error'
        elif self.warnings:
            self._status = 'warning'
        else:
            self._status = 'success'

    @property
    def status(self) -> str:
        return self._status

    @cached_property
    def errors(self) -> list[Issue]:
        ret = [issue for issue in self.issues if issue.is_error]
        ret.sort(key=lambda issue: (issue.file, issue.lineno or 0))
        return ret

    @cached_property
    def warnings(self) -> list[Issue]:
        ret = [issue for issue in self.issues if issue.is_warning]
        ret.sort(key=lambda issue: (issue.file, issue.lineno or 0))
        return ret


class Results:
    def __init__(self, results: list[tuple[Path, Result]]) -> None:
        self.results = results
        self.status = 'success'
        self.failures: list[tuple[Path, Result]] = []
        for r in results:
            status = r[1].status
            if status == 'error':
                self.status = 'error'
                self.failures.append(r)
            elif status == 'warning':
                self.failures.append(r)
                if self.status != 'error':
                    self.status = 'warning'

    def map_failures(
        self,
        callback: FailureCallback,
    ) -> None:

        def group(x: list[Issue]):
            return itertools.groupby(x, key=lambda i: i.file)

        for path, result in self.failures:
            errors = result.errors
            warnings = result.warnings
            callback(
                path=path,
                errors=group(errors),
                warnings=group(warnings),
            )


def parse(data: str) -> Result:
    obj = ET.fromstring(data)
    if obj.tag != 'issues':
        msg = f'Expected <issues> root element, got <{obj.tag}>'
        raise ValueError(msg)
    issues: list[Issue] = []
    for issue in obj.findall('issue'):
        locations = [i.attrib for i in issue.findall('location')]
        issues.extend(Issue.parse({**issue.attrib, 'location': locations}))
    return Result(issues)


def fetch_xml(
    pattern: tuple[str, ...],
    base_dir: Path | None,
    follow_symlinks: bool = True,
) -> Iterator[tuple[Path, str]]:
    base_dir = base_dir or Path.cwd()
    globber = itertools.chain.from_iterable(base_dir.glob(p) for p in pattern)
    for path in globber:
        if follow_symlinks:
            path = path.resolve(strict=True)
        if not path.is_file():
            continue
        data = path.read_text(encoding='utf-8')
        yield path, data


def check(
    *pattern: str,
    base_dir: Path | None = None,
    follow_symlinks: bool = True,
) -> Results:
    xmls = fetch_xml(
        pattern, base_dir=base_dir, follow_symlinks=follow_symlinks
    )
    results = [(path, parse(data)) for path, data in xmls]
    if not results:
        msg = f'No files found matching {pattern}'
        raise FileNotFoundError(msg)
    return Results(results)


def relative_to(path: Path, base_dir: Path) -> Path:
    try:
        return path.relative_to(base_dir)
    except ValueError:
        return path


def build_details(
    issues_per_file: Iterable[tuple[str, Iterable[Issue]]], base_dir: Path
) -> str | None:
    if not issues_per_file:
        return None
    summaries: list[str] = []
    for f, issues in issues_per_file:
        file = Path(f)
        details = [build_issue_details(issue) for issue in issues]
        summaries.extend((
            '\n',
            f'#### {relative_to(file, base_dir)} ({len(details)} issues)',
        ))
        summaries.extend(details)
    return '\n'.join(summaries)


def build_issue_details(issue: Issue) -> str:
    detail: list[str] = []
    if issue.lineno:
        detail.append(
            f'* **Line#{issue.lineno}** - {issue.id}: {issue.message}'
        )
    else:
        detail.append(f'* {issue.id}: {issue.message}')
    if issue.error_line_1 and issue.error_line_2:
        detail.extend((
            '  ```',
            f'  {issue.error_line_1}',
            f'  {issue.error_line_2}',
            '  ```',
        ))
    detail.append('')
    return '\n'.join(detail)


def result_icon(status: str) -> str:
    match status:
        case 'error':
            return '\u274c'
        case 'warning':
            return '\u26a0\ufe0f'
        case 'success':
            return '\u2705'
        case _:
            msg = f'Unknown status: {status}'
            raise ValueError(msg)


def summary(
    ret: list[str],
    base_dir: Path,
    path: Path,
    errors: Iterable[tuple[str, Iterable[Issue]]],
    warnings: Iterable[tuple[str, Iterable[Issue]]],
) -> None:
    ret.append(f'### {relative_to(path, base_dir)}')
    error_details = build_details(errors, base_dir)
    if error_details:
        ret.append(
            f'<details><summary>{result_icon("error")} Errors</summary>'
            f'{error_details}</details>'
        )

    warning_details = build_details(warnings, base_dir)
    if warning_details:
        ret.append(
            f'<details><summary>{result_icon("warning")} Warnings</summary>'
            f'{warning_details}</details>'
        )


def report(results: Results, base_dir: Path) -> str:
    ret = [f'## {result_icon(results.status)} Android Lint']
    if not results.failures:
        ret.append('No issues found.')
    else:
        results.map_failures(partial(summary, ret=ret, base_dir=base_dir))
    return '\n\n'.join(ret).strip() + '\n'


def main(argv: Iterable[str] | None = None) -> int:
    """Check Android Lint XML reports and summarize the results."""
    parser = argparse.ArgumentParser(description=main.__doc__)
    parser.add_argument(
        '-i',
        '--input',
        required=True,
        type=Path,
        help=(
            'Glob pattern to match Android Lint XML reports. '
            'Can be repeated to match multiple patterns.'
        ),
        action='append',
    )
    parser.add_argument(
        '-L',
        '--follow-symlinks',
        action='store_true',
        help='Follow symlinks when searching for XML reports',
    )
    parser.add_argument(
        '-w',
        '--fail-on-warnings',
        action='store_true',
        help='Fail the build if warnings are found',
    )
    parser.add_argument(
        '-C',
        '--base-dir',
        type=Path,
        help='Base directory to use for relative paths in the report',
        default=Path.cwd(),
    )
    parser.add_argument(
        '-o',
        '--output',
        default='-',
        help='Output file for the summary report',
        required=False,
    )
    args = parser.parse_args(argv)
    if args.output == '-':
        write = sys.stdout.write
    else:
        write = partial(Path(args.output).write_text, encoding='utf-8')
    results = check(
        *args.input,
        base_dir=args.base_dir,
        follow_symlinks=args.follow_symlinks,
    )
    summary = report(results, args.base_dir)
    write(summary)
    if results.status == 'warning':
        failed = args.fail_on_warnings
    else:
        failed = results.status != 'success'
    return int(failed)


if __name__ == '__main__':
    sys.exit(main())
