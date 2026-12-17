using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Reflection;
using System.Runtime.CompilerServices;
using System.Threading.Tasks;

[assembly: CompilationRelaxations(8)]
[assembly: RuntimeCompatibility(WrapNonExceptionThrows = true)]
[assembly: Debuggable(DebuggableAttribute.DebuggingModes.IgnoreSymbolStoreSequencePoints)]
[assembly: AssemblyVersion("0.0.0.0")]
[module: RefSafetyRules(11)]
namespace Atlas.Demo;

public sealed class Complex<T>
{
	public int[,] Grid;

	public Dictionary<string, List<T[]>> Groups;

	public string Name { get; set; }

	public int Total(ref int value, int[] points, T item)
	{
		foreach (int num in points)
		{
			value += num;
		}
		return value;
	}

	public U Echo<U>(U item)
	{
		return item;
	}

	public async Task<int> Later(int input)
	{
		await Task.Yield();
		return input + 1;
	}

	public int Guard(int x)
	{
		try
		{
			if (x < 0)
			{
				throw new ArgumentException();
			}
			return 250 / x;
		}
		catch (DivideByZeroException)
		{
			return 0;
		}
		catch (ArgumentException)
		{
			return -1;
		}
	}
}
