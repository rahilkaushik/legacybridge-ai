import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface CobolAnalysis {
  id: string;
  filename: string;
  sourceCode: string;
  parsedStructureJson: string;
  summary?: string;
  businessRules?: string;
  migrationSuggestions?: string;
  createdAt: string;
}

@Injectable({
  providedIn: 'root'
})
export class ApiService {
  private baseUrl = 'http://localhost:8080/analyze';

  constructor(private http: HttpClient) {}

  getAnalysis(id: string): Observable<CobolAnalysis> {
    return this.http.get<CobolAnalysis>(`${this.baseUrl}/${id}`);
  }

  uploadFile(file: File): Observable<CobolAnalysis> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<CobolAnalysis>(this.baseUrl, formData);
  }

  getSummary(id: string): Observable<{ summary: string }> {
    return this.http.get<{ summary: string }>(`${this.baseUrl}/${id}/summary`);
  }

  getRules(id: string): Observable<{ rules: string }> {
    return this.http.get<{ rules: string }>(`${this.baseUrl}/${id}/rules`);
  }

  getMigration(id: string): Observable<{ migration: string }> {
    return this.http.get<{ migration: string }>(`${this.baseUrl}/${id}/migration`);
  }
}
